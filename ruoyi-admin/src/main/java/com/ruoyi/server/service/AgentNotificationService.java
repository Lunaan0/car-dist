package com.ruoyi.server.service;

import com.ruoyi.server.entity.vo.SalesmanNotificationPageVO;
import com.ruoyi.server.entity.vo.SalesmanNotificationVO;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.server.mapper.SalesmanNotificationMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 代理 App 个人消息中心。
 *
 * <p>代理、业务员和车主的站内消息最终都落在统一的消息日志及个人已读表中，
 * 因此这里复用查询 Mapper，只增加代理经营协议生效校验和代理端接口边界。
 * 所有读写操作都把当前用户 ID 传入 Mapper，避免客户端通过消息 ID 越权读取其他账号的消息。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentNotificationService {

    /** 与通知配置装配器保持同一白名单，防止客户端用任意场景编码探测日志表。 */
    private static final Set<String> SUPPORTED_SCENES = Set.of(
        "order", "lead", "after_sale", "insurance_renewal", "commission", "withdrawal",
        "performance", "system_announcement", "benefit", "exception", "maintenance_appointment_change",
        "technician_order_assignment", "vehicle_maintenance_due", "repayment_overdue",
        "repayment_due_reminder", "store_staff_application", "owner_license_formal_doc_rejected",
        "agent_work_plan", "agent_operation_reminder");

    private final SalesmanNotificationMapper mapper;
    private final DistOrderMapper orderMapper;
    private final AgentActivationService agentActivationService;
    private final DistMessageNotifyService messageNotifyService;
    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;

    /**
     * 将带门店归属的业务事件发送给该门店对应的有效区域代理。
     *
     * <p>门店保存了下单时解析出的省、市、区县代理 ID，使用这些快照关系可以避免
     * 组织调整后把历史业务错误推给新代理。通知失败只记录日志，业务 Outbox 仍由原有
     * 业务员、门店和后台通知链路负责重试。</p>
     */
    public void dispatchForStoreFromOutbox(String sceneCode, Long storeId, String outId,
                                            Map<String, String> templateParams,
                                            String businessTargetType, Long businessOrderId) {
        if (storeId == null || sceneCode == null || outId == null) {
            return;
        }
        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            return;
        }
        Set<Long> agentIds = new LinkedHashSet<>();
        agentIds.add(store.getDistrictAgentId());
        agentIds.add(store.getCityAgentId());
        agentIds.add(store.getProvinceAgentId());
        agentIds.remove(null);
        RuntimeException dispatchFailure = null;
        for (Long agentId : agentIds) {
            try {
                dispatchToAgent(sceneCode, agentId, outId, templateParams, businessTargetType, businessOrderId);
            } catch (RuntimeException exception) {
                // 继续处理同一门店的其他层级代理，最后抛出失败让 Outbox 重试，避免部分收件人被静默遗漏。
                if (dispatchFailure == null) {
                    dispatchFailure = exception;
                }
            }
        }
        if (dispatchFailure != null) {
            throw dispatchFailure;
        }
    }

    /**
     * 根据已持久化的购车订单解析门店，再向该门店的省、市、区县代理发送消息。
     *
     * <p>还款、保险和车辆保养提醒的 Outbox 只携带订单 ID，不能让客户端或调用方自行
     * 传入门店归属；统一在这里读取订单快照，避免组织调整后把消息发到错误辖区。</p>
     */
    public void dispatchForOrderFromOutbox(String sceneCode, Long orderId, String outId,
                                            Map<String, String> templateParams,
                                            String businessTargetType) {
        if (orderId == null || orderId <= 0 || orderMapper == null) {
            return;
        }
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null || order.getStoreId() == null) {
            return;
        }
        dispatchForStoreFromOutbox(sceneCode, order.getStoreId(), outId, templateParams,
            businessTargetType, orderId);
    }

    /**
     * 将已经由业务 Outbox 渲染好的个人消息复制到门店辖区代理收件箱。
     *
     * <p>提现结果等场景的原始个人通知文案由财务业务统一生成，不能再次按场景模板拼接，
     * 否则审核原因、付款凭证等动态字段会丢失。因此这里仅复用统一的代理资格校验和
     * 站内日志幂等链路，不触碰原申请人的收件箱记录。</p>
     */
    public void dispatchRenderedForStoreFromOutbox(String sceneCode, Long storeId, String outId,
                                                    String title, String content,
                                                    String businessTargetType, Long businessOrderId) {
        if (storeId == null || sceneCode == null || outId == null
            || ((title == null || title.isBlank()) && (content == null || content.isBlank()))) {
            return;
        }
        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            return;
        }
        Set<Long> agentIds = new LinkedHashSet<>();
        agentIds.add(store.getDistrictAgentId());
        agentIds.add(store.getCityAgentId());
        agentIds.add(store.getProvinceAgentId());
        agentIds.remove(null);
        RuntimeException dispatchFailure = null;
        for (Long agentId : agentIds) {
            try {
                agentActivationService.requireEffective(agentId);
            } catch (ServiceException exception) {
                // 代理停用或未签约是确定性跳过，不能让提现 Outbox 无限重试。
                log.info("代理渲染通知接收人当前不可用，sceneCode={}, receiverUserId={}, outId={}, reason={}",
                    sceneCode, agentId, outId, exception.getMessage());
                continue;
            }
            try {
                messageNotifyService.publishPersonalInAppNotificationFromOutbox(sceneCode, agentId, outId,
                    title, content, businessTargetType, businessOrderId);
            } catch (RuntimeException exception) {
                if (dispatchFailure == null) {
                    dispatchFailure = exception;
                }
                log.warn("代理渲染通知派发失败，sceneCode={}, receiverUserId={}, outId={}",
                    sceneCode, agentId, outId, exception);
            }
        }
        if (dispatchFailure != null) {
            throw dispatchFailure;
        }
    }

    /** 系统公告没有门店归属，向全部当前有效代理各写入一份个人收件箱消息。 */
    public void dispatchToAllFromOutbox(String sceneCode, String outId, Map<String, String> templateParams,
                                        String businessTargetType, Long businessOrderId) {
        List<DistUser> agents = distUserService.list(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DistUser>()
            .in(DistUser::getRoleType, DistUserRoleType.PROVINCE_AGENT,
                DistUserRoleType.CITY_AGENT, DistUserRoleType.DISTRICT_AGENT)
            .eq(DistUser::getStatus, false)
            .and(wrapper -> wrapper.isNull(DistUser::getJobStatus)
                .or().eq(DistUser::getJobStatus, "")
                .or().eq(DistUser::getJobStatus, "active")));
        RuntimeException dispatchFailure = null;
        for (DistUser agent : agents) {
            if (agent == null || agent.getId() == null) {
                continue;
            }
            try {
                dispatchToAgent(sceneCode, agent.getId(), outId, templateParams, businessTargetType, businessOrderId);
            } catch (RuntimeException exception) {
                if (dispatchFailure == null) {
                    dispatchFailure = exception;
                }
            }
        }
        if (dispatchFailure != null) {
            throw dispatchFailure;
        }
    }

    private void dispatchToAgent(String sceneCode, Long agentId, String outId,
                                 Map<String, String> templateParams,
                                 String businessTargetType, Long businessOrderId) {
        try {
            // 账号停用、离职或未完成签约是确定性跳过，不应让历史业务事件无限重试。
            agentActivationService.requireEffective(agentId);
        } catch (ServiceException exception) {
            log.info("代理通知接收人当前不可用，sceneCode={}, receiverUserId={}, outId={}, reason={}",
                sceneCode, agentId, outId, exception.getMessage());
            return;
        }
        try {
            DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
            dto.setSceneCode(sceneCode);
            dto.setReceiverUserId(agentId);
            dto.setOutId(outId);
            dto.setBusinessTargetType(businessTargetType);
            dto.setBusinessOrderId(businessOrderId);
            dto.setAppPushTemplateParams(templateParams);
            dto.setSmsTemplateParams(templateParams);
            dto.setWechatData(templateParams);
            messageNotifyService.dispatchRecipientSceneNotification(dto);
        } catch (Exception exception) {
            log.warn("代理个人通知派发失败，sceneCode={}, receiverUserId={}, outId={}",
                sceneCode, agentId, outId, exception);
            throw new ServiceException("代理个人通知写入失败: " + exception.getMessage());
        }
    }

    public SalesmanNotificationPageVO listNotifications(Long userId, Integer pageNum, Integer pageSize,
                                                         String readStatus, String sceneCode) {
        requireEffectiveAgent(userId);
        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, 20, 100);
        String normalizedStatus = normalizeReadStatus(readStatus);
        String normalizedSceneCode = messageNotifyService.normalizeSceneCode(sceneCode);
        if (normalizedSceneCode != null && !SUPPORTED_SCENES.contains(normalizedSceneCode)) {
            throw new ServiceException("不支持的通知场景编码: " + normalizedSceneCode);
        }
        long total = mapper.countNotifications(userId, normalizedStatus, normalizedSceneCode);
        long offset = (long) (current - 1) * size;
        List<SalesmanNotificationVO> records = offset >= total
            ? Collections.emptyList()
            : mapper.selectNotificationPage(userId, normalizedStatus, normalizedSceneCode, offset, size);
        return SalesmanNotificationPageVO.builder()
            .total(total)
            .pages(total == 0 ? 0 : (total + size - 1) / size)
            .current(current)
            .size(size)
            .unreadCount(mapper.countUnread(userId))
            .records(records)
            .build();
    }

    /** 打开详情即标记已读，但不会改变消息关联业务的处理状态。 */
    @Transactional(rollbackFor = Exception.class)
    public SalesmanNotificationVO getNotification(Long userId, Long notificationId) {
        requireEffectiveAgent(userId);
        requireOwned(userId, notificationId);
        mapper.markRead(userId, notificationId);
        SalesmanNotificationVO notification = mapper.selectNotificationDetail(userId, notificationId);
        if (notification == null) {
            throw new ServiceException("通知不存在或当前不可见");
        }
        return notification;
    }

    public long countUnread(Long userId) {
        requireEffectiveAgent(userId);
        return mapper.countUnread(userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long notificationId) {
        requireEffectiveAgent(userId);
        requireOwned(userId, notificationId);
        mapper.markRead(userId, notificationId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        requireEffectiveAgent(userId);
        mapper.markAllRead(userId);
    }

    private void requireEffectiveAgent(Long userId) {
        if (userId == null) {
            throw new ServiceException("当前登录账号无效");
        }
        agentActivationService.requireEffective(userId);
    }

    private void requireOwned(Long userId, Long notificationId) {
        if (notificationId == null || mapper.countOwnedNotification(userId, notificationId) == 0) {
            throw new ServiceException("通知不存在或无权访问");
        }
    }

    private String normalizeReadStatus(String readStatus) {
        if (readStatus == null || readStatus.isBlank() || "all".equals(readStatus)) {
            return null;
        }
        if ("unread".equals(readStatus) || "read".equals(readStatus)) {
            return readStatus;
        }
        throw new ServiceException("通知状态只支持 all、unread 或 read");
    }
}
