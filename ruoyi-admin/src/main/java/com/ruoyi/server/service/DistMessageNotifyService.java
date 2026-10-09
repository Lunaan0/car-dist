package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistMessageNotifyLog;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserReminderSetting;
import com.ruoyi.server.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.server.entity.dto.DistMessageNotifySceneDTO;
import com.ruoyi.server.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.server.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.server.service.IDistMessageNotifyConfigService;
import com.ruoyi.server.service.IDistUserReminderSettingService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.extend.model.AliyunSmsSendResult;
import com.ruoyi.extend.service.AliyunSmsService;
import com.ruoyi.extend.service.impl.WeChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DistMessageNotifyService {

    /** 通知留痕表 out_id 的最大字符数；数据库字段与此上限保持一致，避免幂等键被数据库静默截断。 */
    private static final int MAX_OUT_ID_LENGTH = 128;

    /** Outbox event names for backend-only publish/process operations. */
    public static final String EVENT_BACKEND_SCENE_PUBLISH = "BACKEND_SCENE_PUBLISH";
    public static final String EVENT_BACKEND_SCENE_PROCESS = "BACKEND_SCENE_PROCESS";
    public static final String EVENT_PERSONAL_SCENE_PUBLISH = "PERSONAL_SCENE_PUBLISH";

    private final IDistMessageNotifyConfigService distMessageNotifyConfigService;
    private final IDistUserService distUserService;
    private final IDistUserReminderSettingService distUserReminderSettingService;
    private final AliyunSmsService aliyunSmsService;
    private final WeChatService weChatService;
    private final WeChatProperties weChatProperties;
    private final DistMessageNotifyLogMapper distMessageNotifyLogMapper;
    private final DistMessageNotifyChannelStateService channelStateService;
    private final SysBusinessNoticeBridgeService sysBusinessNoticeBridgeService;
    private final ObjectMapper objectMapper;

    /**
     * 标准化通知场景编码查询条件。
     *
     * <p>门店端、业务员端及后续通知消费者都使用通知日志表的同一 scene_code 字段，因此空值口径、
     * 前后空格处理和字段长度限制必须保持一致。空白值返回 null，表示不按场景筛选。</p>
     */
    public String normalizeSceneCode(String sceneCode) {
        if (sceneCode == null || sceneCode.isBlank()) {
            return null;
        }
        String normalized = sceneCode.trim();
        if (normalized.length() > 32) {
            throw new ServiceException("通知场景编码长度不能超过32个字符");
        }
        return normalized;
    }

    /**
     * 统一通知分发入口：读取场景配置后，按 APP、短信、微信三个通道分别尝试发送并沉淀日志。
     */
    public DistMessageNotifyDispatchVO dispatchSceneNotification(DistMessageNotifyDispatchDTO dto) {
        return dispatchSceneNotification(dto, true);
    }

    /**
     * 只向已经解析出的 App 接收人分发消息，不再镜像一条后台待办。
     * 适用于金融审批结果等场景：后台职责工单已经由订单编排服务按金融岗位创建，
     * 这里仅告知归属业务员或门店，避免同一业务事实产生两份不同部门范围的后台任务。
     */
    public DistMessageNotifyDispatchVO dispatchRecipientSceneNotification(DistMessageNotifyDispatchDTO dto) {
        return dispatchSceneNotification(dto, false);
    }

    private DistMessageNotifyDispatchVO dispatchSceneNotification(DistMessageNotifyDispatchDTO dto,
                                                                    boolean publishBackend) {
        if (dto == null) {
            throw new ServiceException("通知分发参数不能为空");
        }
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, dto.getSceneCode());
        DistUser receiver = dto.getReceiverUserId() == null ? null : distUserService.getById(dto.getReceiverUserId());
        DistMessageNotifyDispatchVO result = new DistMessageNotifyDispatchVO();
        result.setSceneCode(sceneConfig.getSceneCode());
        result.setSceneName(sceneConfig.getSceneName());
        DistMessageNotifyLog claimedLog = claimDispatchLog(dto, sceneConfig, receiver);
        if (requiresIdempotentClaim(dto) && claimedLog == null) {
            DistMessageNotifyLog existingLog = findDispatchLog(dto, sceneConfig, receiver);
            if (existingLog == null) {
                // 没有可核对的留痕时，可能是并发写入尚未可见或数据不一致；不能把 Outbox 事件当成已发送。
                throw new ServiceException("通知发送留痕暂不可见，请稍后重试");
            }
            if ("processing".equals(existingLog.getDispatchStatus())) {
                // Outbox 与消息发送租约均为五分钟。租约尚未到期表示另一个消费者仍持有发送权，
                // 此时必须保持 Outbox 待处理，不能把“处理中”误当成“已经发送”。
                throw new ServiceException("相同业务通知仍在处理中，请稍后重试");
            }
            result.setAppPushAttempted(false);
            result.setAppPushSuccess(false);
            result.setAppPushMessage("相同业务通知正在发送或已发送");
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("相同业务通知正在发送或已发送");
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("相同业务通知正在发送或已发送");
            return result;
        }
        // 三个通道彼此独立，任一通道失败都不阻断其他通道尝试。
        if (!restoreInAppResult(result, claimedLog)) {
            applyAppPushResult(result, config, sceneConfig, dto.getAppPushTemplateParams());
        }
        if (!restoreSuccessfulSmsResult(result, claimedLog)) {
            applySmsResult(result, config, sceneConfig, dto, receiver, claimedLog);
        }
        if (!restoreSuccessfulWechatResult(result, claimedLog)) {
            applyWechatResult(result, config, sceneConfig, dto, receiver, claimedLog);
        }
        persistDispatchLog(dto, result, receiver, claimedLog == null ? null : claimedLog.getId());
        if (publishBackend) {
            publishBackendNotice(config, sceneConfig, dto);
        }
        return result;
    }

    /**
     * 发布只面向后台处理部门的业务通知。
     *
     * <p>提现申请这类待办不应借用业务员的 APP、短信或微信收件箱，否则会向申请人发送不匹配的
     * 文案并产生无意义的渠道留痕。这里仍复用统一的全局及场景开关，通知正文由场景模板渲染，
     * 接收部门和铃铛可见范围则由 {@link SysBusinessNoticeBridgeService} 统一控制。</p>
     *
     * <p>若调用点处于事务内，必须等业务数据真正提交后再创建后台通知；提交失败的提现申请
     * 不能留下待处理消息。通知写入异常只记录日志，避免辅助提醒能力反向回滚已经成功的业务申请。</p>
     */
    public void publishBackendSceneNotification(String sceneCode, String outId, Map<String, String> templateParams) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)) {
            return;
        }
        try {
            DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
            DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
            if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())) {
                return;
            }
            String title = renderTemplate(sceneConfig.getAppPushTitleTemplate(), templateParams);
            String content = renderTemplate(sceneConfig.getAppPushContentTemplate(), templateParams);
            Runnable publishTask = () -> {
                try {
                    sysBusinessNoticeBridgeService.publish(sceneCode, outId, title, content);
                } catch (Exception exception) {
                    log.error("后台业务通知写入失败，sceneCode={}, outId={}", sceneCode, outId, exception);
                }
            };
            // 只有当前确实处于事务中时才延迟到提交后执行；某些异步/测试上下文可能开启了
            // synchronization 但没有实际事务，此时注册 afterCommit 不会被触发，通知会静默丢失。
            if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        publishTask.run();
                    }
                });
                return;
            }
            publishTask.run();
        } catch (Exception exception) {
            log.error("后台业务通知配置读取失败，sceneCode={}, outId={}", sceneCode, outId, exception);
        }
    }

    /**
     * Publishes a backend-only notice from an outbox consumer. The consumer already runs after the producer
     * transaction commits, so this method deliberately neither registers an after-commit callback nor swallows
     * errors: an infrastructure failure must return the event to the outbox retry/dead-letter flow.
     */
    public void publishBackendSceneNotificationFromOutbox(String sceneCode, String outId,
                                                           Map<String, String> templateParams) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)) {
            throw new ServiceException("后台业务通知缺少场景或业务键");
        }
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())) {
            return;
        }
        Long storeId = parseLong(templateParams == null ? null : templateParams.get("storeId"));
        String businessNo = templateParams == null ? null : templateParams.get("businessNo");
        sysBusinessNoticeBridgeService.publish(sceneCode, outId,
            renderTemplate(sceneConfig.getAppPushTitleTemplate(), templateParams),
            renderTemplate(sceneConfig.getAppPushContentTemplate(), templateParams), storeId, businessNo);
    }

    /**
     * Outbox 事件携带已解析的部门和正文时，按事件正文原样投递。
     * 订单工作流使用该入口，避免消费者重新读取变化中的任务快照后把通知发给错误部门。
     */
    public void publishBackendSceneNotificationFromOutbox(String sceneCode, String outId,
                                                           List<String> departmentNames, String title,
                                                           String content, boolean includeSuperAdmin) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId)
            || departmentNames == null || departmentNames.isEmpty()
            || StringUtils.isEmpty(title) || StringUtils.isEmpty(content)) {
            throw new ServiceException("后台业务通知事件缺少部门、场景或正文");
        }
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())) {
            return;
        }
        sysBusinessNoticeBridgeService.publishToDepartments(sceneCode, outId, departmentNames, title, content,
            includeSuperAdmin);
    }

    /**
     * Completes a backend task from an outbox consumer. User id {@code 0} is the explicit automated-workflow
     * operator; the recipient mapper treats it as a deliberate all-recipient transition, never as a logged-in user.
     */
    public void processBackendSceneNotificationFromOutbox(String sceneCode, String outId,
                                                           String processStatus, String remark) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId) || StringUtils.isEmpty(processStatus)) {
            throw new ServiceException("后台待办处理缺少场景、业务键或状态");
        }
        sysBusinessNoticeBridgeService.processBusinessEvent(0L, sceneCode, outId, processStatus, remark);
    }

    /** Prefix variant used when an aggregate has multiple versioned phase notifications. */
    public void processBackendSceneNotificationsByOutIdPrefixFromOutbox(String sceneCode, String outIdPrefix,
                                                                         String processStatus, String remark) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outIdPrefix) || StringUtils.isEmpty(processStatus)) {
            throw new ServiceException("后台待办事件缺少场景、业务键或状态");
        }
        sysBusinessNoticeBridgeService.processBusinessEventsByOutIdPrefix(0L, sceneCode, outIdPrefix,
            processStatus, remark);
    }

    /**
     * Mirrors a completed business workflow into the independent backend task inbox. This intentionally does not mark
     * ordinary system announcements as read, because reading a notice and completing the related business operation
     * are separate states.
     */
    public void processBackendSceneNotification(String sceneCode, String outId, String processStatus, String remark) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outId) || StringUtils.isEmpty(processStatus)) {
            return;
        }
        Runnable task = () -> {
            try {
                sysBusinessNoticeBridgeService.processBusinessEvent(resolveProcessOperatorUserId(), sceneCode, outId,
                    processStatus, remark);
            } catch (Exception exception) {
                log.error("Failed to update backend business notification, sceneCode={}, outId={}", sceneCode, outId,
                    exception);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()
            && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
            return;
        }
        task.run();
    }

    /**
     * Completes earlier phases of one backend-owned workflow before a later phase is published. The prefix is always
     * constructed by server-side services and is never accepted from an API request.
     */
    public void processBackendSceneNotificationsByOutIdPrefix(String sceneCode, String outIdPrefix,
                                                                String processStatus, String remark) {
        if (StringUtils.isEmpty(sceneCode) || StringUtils.isEmpty(outIdPrefix) || StringUtils.isEmpty(processStatus)) {
            return;
        }
        Runnable task = () -> {
            try {
                sysBusinessNoticeBridgeService.processBusinessEventsByOutIdPrefix(resolveProcessOperatorUserId(), sceneCode,
                    outIdPrefix, processStatus, remark);
            } catch (Exception exception) {
                log.error("Failed to update backend business notifications, sceneCode={}, outIdPrefix={}", sceneCode,
                    outIdPrefix, exception);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()
            && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
            return;
        }
        task.run();
    }

    /**
     * 为指定 App 用户创建只在个人通知中心展示的站内通知。
     *
     * <p>该入口用于提现审核结果等“告知申请人”的消息：它复用全局、场景和 App 通道开关，
     * 但不发送短信、微信，也不桥接后台部门铃铛。标题和正文由已经完成状态判断的业务服务传入，
     * 避免把面向财务人员的提现待办模板错误发送给申请人。</p>
     *
     * <p>通知在主事务提交后写入，并通过场景、接收人和业务键的唯一约束保证同一状态只生成一次。
     * 通知失败仅记录日志，不能反向回滚已经成功的审核或付款操作。</p>
     */
    public void publishPersonalInAppNotification(String sceneCode, Long receiverUserId, String outId,
                                                  String title, String content) {
        publishPersonalInAppNotification(sceneCode, receiverUserId, outId, title, content, null, null);
    }

    /**
     * 为指定 App 用户创建站内通知，并保留业务详情跳转目标。
     * 与无目标重载保持相同的事务提交后写入和异常吞吐语义。
     */
    public void publishPersonalInAppNotification(String sceneCode, Long receiverUserId, String outId,
                                                  String title, String content, String businessTargetType,
                                                  Long businessOrderId) {
        if (StringUtils.isEmpty(sceneCode) || receiverUserId == null || StringUtils.isEmpty(outId)
            || (StringUtils.isEmpty(title) && StringUtils.isEmpty(content))) {
            return;
        }
        Runnable publishTask = () -> doPublishPersonalInAppNotification(
            sceneCode, receiverUserId, outId, title, content, businessTargetType, businessOrderId);
        if (TransactionSynchronizationManager.isSynchronizationActive()
            && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publishTask.run();
                }
            });
            return;
        }
        publishTask.run();
    }

    /** Outbox variant used by transactional business services; transient persistence failures must be retried. */
    public void publishPersonalInAppNotificationFromOutbox(String sceneCode, Long receiverUserId, String outId,
                                                            String title, String content) {
        publishPersonalInAppNotificationFromOutbox(sceneCode, receiverUserId, outId, title, content, null, null);
    }

    /** Outbox variant that preserves a business target for App notification detail navigation. */
    public void publishPersonalInAppNotificationFromOutbox(String sceneCode, Long receiverUserId, String outId,
                                                            String title, String content, String businessTargetType,
                                                            Long businessOrderId) {
        if (StringUtils.isEmpty(sceneCode) || receiverUserId == null || StringUtils.isEmpty(outId)
            || (StringUtils.isEmpty(title) && StringUtils.isEmpty(content))) {
            throw new ServiceException("个人通知事件缺少接收人、场景或业务键");
        }
        doPublishPersonalInAppNotification(sceneCode, receiverUserId, outId, title, content,
            businessTargetType, businessOrderId, true);
    }

    /**
     * 新版 Outbox 个人通知入口：事件只冻结模板参数，标题和正文在消费时按当前场景配置渲染。
     * 未提供运行时参数的占位符由 {@link #renderTemplate(String, Map)} 保留，便于暴露业务契约错误。
     */
    public void publishPersonalInAppNotificationTemplateFromOutbox(String sceneCode, Long receiverUserId,
                                                                    String outId,
                                                                    Map<String, String> templateParams,
                                                                    String businessTargetType,
                                                                    Long businessOrderId) {
        if (StringUtils.isEmpty(sceneCode) || receiverUserId == null || StringUtils.isEmpty(outId)) {
            throw new ServiceException("个人模板通知事件缺少接收人、场景或业务键");
        }
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
        doPublishPersonalInAppNotification(sceneCode, receiverUserId, outId,
            renderTemplate(sceneConfig.getAppPushTitleTemplate(), templateParams),
            renderTemplate(sceneConfig.getAppPushContentTemplate(), templateParams),
            businessTargetType, businessOrderId, true);
    }

    private void doPublishPersonalInAppNotification(String sceneCode, Long receiverUserId, String outId,
                                                    String title, String content, String businessTargetType,
                                                    Long businessOrderId) {
        doPublishPersonalInAppNotification(sceneCode, receiverUserId, outId, title, content,
            businessTargetType, businessOrderId, false);
    }

    private void doPublishPersonalInAppNotification(String sceneCode, Long receiverUserId, String outId,
                                                    String title, String content, String businessTargetType,
                                                    Long businessOrderId, boolean propagateFailure) {
        try {
            DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
            DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
            if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
                config.getAppPushEnabled(), sceneConfig.getAppPushEnabled())) {
                return;
            }
            DistUser receiver = distUserService.getById(receiverUserId);
            if (receiver == null) {
                log.warn("个人站内通知接收人不存在，sceneCode={}, receiverUserId={}, outId={}",
                    sceneCode, receiverUserId, outId);
                return;
            }
            DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
            dto.setSceneCode(sceneCode);
            dto.setReceiverUserId(receiverUserId);
            dto.setOutId(outId);
            dto.setBusinessTargetType(businessTargetType);
            dto.setBusinessOrderId(businessOrderId);

            DistMessageNotifyLog claimedLog = claimDispatchLog(dto, sceneConfig, receiver);
            if (claimedLog == null) {
                DistMessageNotifyLog existing = findDispatchLog(dto, sceneConfig, receiver);
                if (existing == null) {
                    throw new ServiceException("通知发送留痕暂不可见，请稍后重试");
                }
                if (propagateFailure && (!Boolean.TRUE.equals(existing.getAppPushSuccess())
                    || "processing".equals(existing.getDispatchStatus()))) {
                    throw new ServiceException("个人通知仍在处理中，请按原业务键重试");
                }
                return;
            }
            DistMessageNotifyDispatchVO result = new DistMessageNotifyDispatchVO();
            result.setSceneCode(sceneConfig.getSceneCode());
            result.setSceneName(sceneConfig.getSceneName());
            // 个人通知中心以通知日志作为站内收件箱；这里的成功表示站内消息已经生成，
            // 不代表调用了尚未接入的第三方手机推送供应商。
            result.setAppPushAttempted(true);
            result.setAppPushSuccess(true);
            result.setAppPushTitle(title);
            result.setAppPushContent(content);
            result.setAppPushMessage("站内个人通知已生成");
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("本次仅生成站内个人通知");
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("本次仅生成站内个人通知");
            persistDispatchLog(dto, result, receiver, claimedLog.getId());
        } catch (Exception exception) {
            if (propagateFailure) {
                throw new ServiceException("个人站内通知写入失败: " + exception.getMessage());
            }
            log.error("个人站内通知写入失败，sceneCode={}, receiverUserId={}, outId={}",
                sceneCode, receiverUserId, outId, exception);
        }
    }

    /**
     * 维保改期专用 Outbox 分发入口。站内消息是双方协商凭证，不受普通 App 推送开关影响；
     * 短信仍完整遵守通知总开关、短信总开关、场景短信开关和供应商配置。短信异常会被
     * {@link #applySmsResult} 转成投递日志，不会让已经提交的改期业务回滚。
     */
    public DistMessageNotifyDispatchVO dispatchMandatoryInAppAndOptionalSmsFromOutbox(
        String sceneCode, Long receiverUserId, String outId, String businessTargetType,
        Long businessOrderId, Long appointmentChangeId, String receiverRole,
        Map<String, String> templateParams
    ) {
        DistMessageNotifyConfigDTO config = distMessageNotifyConfigService.getRuntimeConfig();
        DistMessageNotifySceneDTO sceneConfig = resolveSceneConfig(config, sceneCode);
        validateMaintenanceAppointmentChangeTemplates(sceneCode, sceneConfig);
        DistUser receiver = distUserService.getById(receiverUserId);
        if (receiver == null) {
            throw new ServiceException("通知接收用户不存在");
        }
        DistMessageNotifyDispatchDTO dto = new DistMessageNotifyDispatchDTO();
        dto.setSceneCode(sceneCode);
        dto.setReceiverUserId(receiverUserId);
        dto.setOutId(outId);
        dto.setBusinessTargetType(businessTargetType);
        dto.setBusinessOrderId(businessOrderId);
        dto.setAppointmentChangeId(appointmentChangeId);
        dto.setReceiverRole(receiverRole);
        dto.setAppPushTemplateParams(templateParams);
        dto.setSmsTemplateParams(templateParams);

        DistMessageNotifyLog claimedLog = claimDispatchLog(dto, sceneConfig, receiver);
        if (claimedLog == null) {
            DistMessageNotifyLog existingLog = findDispatchLog(dto, sceneConfig, receiver);
            if (existingLog == null) {
                throw new ServiceException("通知发送留痕暂不可见，请稍后重试");
            }
            if ("processing".equals(existingLog.getDispatchStatus())) {
                // 另一个消费者仍持有发送权，或上次进程在外部调用后异常退出。
                // 必须让 Outbox 保持待处理，租约到期后才能判断是否允许重试，不能误记为已发送。
                throw new ServiceException("相同业务通知仍在处理中，请稍后重试");
            }
            DistMessageNotifyDispatchVO duplicate = new DistMessageNotifyDispatchVO();
            duplicate.setSceneCode(sceneConfig.getSceneCode());
            duplicate.setSceneName(sceneConfig.getSceneName());
            duplicate.setAppPushAttempted(false);
            duplicate.setAppPushSuccess(false);
            duplicate.setAppPushMessage("相同业务通知正在发送或已发送");
            duplicate.setSmsAttempted(false);
            duplicate.setSmsSuccess(false);
            duplicate.setSmsMessage("相同业务通知正在发送或已发送");
            return duplicate;
        }
        DistMessageNotifyDispatchVO result = new DistMessageNotifyDispatchVO();
        result.setSceneCode(sceneConfig.getSceneCode());
        result.setSceneName(sceneConfig.getSceneName());
        if (!restoreInAppResult(result, claimedLog)) {
            result.setAppPushAttempted(true);
            result.setAppPushSuccess(true);
            result.setAppPushTitle(renderTemplate(sceneConfig.getAppPushTitleTemplate(), templateParams));
            result.setAppPushContent(renderTemplate(sceneConfig.getAppPushContentTemplate(), templateParams));
            result.setAppPushMessage("站内个人通知已生成");
        }
        if (!restoreSuccessfulSmsResult(result, claimedLog)) {
            // dto 未设置手机号，发送逻辑只会读取服务端用户档案中的已绑定手机号。
            applySmsResult(result, config, sceneConfig, dto, receiver, claimedLog);
        }
        result.setWechatAttempted(false);
        result.setWechatSuccess(false);
        result.setWechatMessage("当前强制站内通知不发送微信订阅消息");
        persistDispatchLog(dto, result, receiver, claimedLog.getId());
        return result;
    }

    /**
     * 改期通知必须写入个人站内收件箱，不能像普通可选通知一样静默跳过。模板若在迁移时被错误
     * 字符集转换，应让 Outbox 保持可重试状态，等待配置修复后再投递，避免继续沉淀乱码消息。
     */
    private void validateMaintenanceAppointmentChangeTemplates(String sceneCode,
                                                                 DistMessageNotifySceneDTO sceneConfig) {
        if (!MaintenanceAppointmentChangeService.SCENE_CODE.equals(sceneCode)) {
            return;
        }
        String title = sceneConfig.getAppPushTitleTemplate();
        String content = sceneConfig.getAppPushContentTemplate();
        if (StringUtils.isEmpty(title) || !title.contains("维保")
            || StringUtils.isEmpty(content) || !content.contains("维保")) {
            log.error("维保改期通知模板编码异常，sceneCode={}", sceneCode);
            throw new ServiceException("维保改期通知模板编码异常，请检查通知配置");
        }
    }

    /**
     * APP 推送当前只返回配置态和占位结果，保留统一返回结构方便后续接入真实推送供应商。
     */
    private void applyAppPushResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config,
                                     DistMessageNotifySceneDTO sceneConfig, Map<String, String> templateParams) {
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getAppPushEnabled(), sceneConfig.getAppPushEnabled())) {
            // 站内收件箱直接以日志中的标题和正文作为可见内容。通道关闭时不写入这两个字段，
            // 既保留本次分发被跳过的审计记录，也不会让已关闭的场景继续生成未读消息。
            result.setAppPushTitle(null);
            result.setAppPushContent(null);
            result.setAppPushAttempted(false);
            result.setAppPushSuccess(false);
            result.setAppPushMessage("APP推送通道未开启");
            return;
        }
        result.setAppPushTitle(renderTemplate(sceneConfig.getAppPushTitleTemplate(), templateParams));
        result.setAppPushContent(renderTemplate(sceneConfig.getAppPushContentTemplate(), templateParams));
        result.setAppPushAttempted(false);
        result.setAppPushSuccess(false);
        result.setAppPushMessage("APP推送通道已预留，当前版本暂未接入具体推送供应商");
    }

    /**
     * 短信发送优先使用显式模板编码，未传时回退到场景默认模板。
     */
    private void applySmsResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig,
                                DistMessageNotifyDispatchDTO dto, DistUser receiver,
                                DistMessageNotifyLog claimedLog) {
        String templateCode = StringUtils.isNotEmpty(dto.getSmsTemplateCode()) ? dto.getSmsTemplateCode() : sceneConfig.getSmsTemplateCode();
        result.setSmsTemplateCode(templateCode);
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getSmsEnabled(), sceneConfig.getSmsEnabled())) {
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("短信通道未开启");
            return;
        }
        String phoneNumber = resolvePhoneNumber(dto, receiver);
        if (StringUtils.isEmpty(phoneNumber)) {
            result.setSmsAttempted(false);
            result.setSmsSuccess(false);
            result.setSmsMessage("缺少短信接收手机号");
            return;
        }
        String claimToken = null;
        if (claimedLog != null) {
            claimToken = channelStateService.tryClaimSms(claimedLog.getId(), templateCode);
            if (claimToken == null) {
                DistMessageNotifyLog latest = distMessageNotifyLogMapper.selectById(claimedLog.getId());
                if (latest != null && DistMessageNotifyChannelStateService.STATUS_SUCCEEDED.equals(latest.getSmsStatus())) {
                    restoreSuccessfulSmsResult(result, latest);
                    return;
                }
                if (latest != null && DistMessageNotifyChannelStateService.STATUS_UNKNOWN.equals(latest.getSmsStatus())) {
                    throw new ServiceException("短信发送结果待人工核对，已阻止自动重发");
                }
                throw new ServiceException("短信通道正在由其他实例发送，请稍后重试");
            }
        }
        try {
            AliyunSmsSendResult sendResult;
            // 指定模板编码时走固定模板发送，否则交给阿里云按场景匹配模板。
            if (StringUtils.isNotEmpty(templateCode)) {
                sendResult = aliyunSmsService.sendSms(phoneNumber, templateCode, dto.getSmsTemplateParams(), dto.getOutId());
            } else {
                sendResult = aliyunSmsService.sendSceneSms(sceneConfig.getSceneCode(), phoneNumber, dto.getSmsTemplateParams(), dto.getOutId());
            }
            result.setSmsAttempted(true);
            result.setSmsSuccess(Boolean.TRUE.equals(sendResult.getSuccess()));
            result.setSmsMessage(sendResult.getMessage());
            result.setSmsCode(sendResult.getCode());
            result.setSmsBizId(sendResult.getBizId());
            if (claimedLog != null && !channelStateService.completeSms(claimedLog.getId(), claimToken,
                Boolean.TRUE.equals(sendResult.getSuccess()), sendResult.getCode(), sendResult.getBizId(), sendResult.getMessage())) {
                throw new ServiceException("短信发送结果保存失败，请核对供应商回执");
            }
        } catch (Exception e) {
            if (claimedLog != null && claimToken != null) {
                // 网络异常无法判断供应商是否已受理，必须永久停止自动重发。
                channelStateService.markSmsUnknown(claimedLog.getId(), claimToken, e.getMessage());
            }
            result.setSmsAttempted(true);
            result.setSmsSuccess(false);
            result.setSmsMessage(e.getMessage());
        }
    }

    /**
     * 微信订阅消息发送前会逐层校验通道开关、openid、模板配置以及用户订阅授权。
     */
    private void applyWechatResult(DistMessageNotifyDispatchVO result, DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig,
                                   DistMessageNotifyDispatchDTO dto, DistUser receiver, DistMessageNotifyLog claimedLog) {
        String templateId = resolveWechatTemplateId(dto, sceneConfig);
        String page = resolveWechatPage(dto, sceneConfig);
        if (weChatProperties.isMockSubscribeMode() && StringUtils.isEmpty(templateId)) {
            // 开发账号尚未申请模板时仍允许用场景编码演练完整的通知分发与日志链路。
            templateId = "mock:" + sceneConfig.getSceneCode();
        }
        result.setWechatTemplateId(templateId);
        if (!isChannelEnabled(config.getConfigEnabled(), sceneConfig.getSceneEnabled(),
            config.getWechatEnabled(), sceneConfig.getWechatEnabled())) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("微信消息通道未开启");
            return;
        }
        String openid = resolveOpenid(dto, receiver);
        if (StringUtils.isEmpty(openid) && !weChatProperties.isMockSubscribeMode()) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("接收用户未绑定微信openid");
            return;
        }
        if (StringUtils.isEmpty(openid)) {
            openid = "mock:user-" + (receiver == null || receiver.getId() == null ? "unknown" : receiver.getId());
        }
        if (StringUtils.isEmpty(templateId)) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("当前场景未配置微信订阅模板ID");
            return;
        }
        // 用户提醒设置既控制是否开启微信订阅，也可限制只接收指定模板。
        if (!canUserReceiveWechatTemplate(receiver, templateId)) {
            result.setWechatAttempted(false);
            result.setWechatSuccess(false);
            result.setWechatMessage("用户未授权当前微信订阅模板或未开启微信订阅提醒");
            return;
        }
        String claimToken = null;
        if (claimedLog != null) {
            claimToken = channelStateService.tryClaimWechat(claimedLog.getId(), templateId);
            if (claimToken == null) {
                DistMessageNotifyLog latest = distMessageNotifyLogMapper.selectById(claimedLog.getId());
                if (latest != null && DistMessageNotifyChannelStateService.STATUS_SUCCEEDED.equals(latest.getWechatStatus())) {
                    restoreSuccessfulWechatResult(result, latest);
                    return;
                }
                if (latest != null && DistMessageNotifyChannelStateService.STATUS_UNKNOWN.equals(latest.getWechatStatus())) {
                    throw new ServiceException("微信订阅消息发送结果待人工核对，已阻止自动重发");
                }
                throw new ServiceException("微信订阅消息正在由其他实例发送，请稍后重试");
            }
        }
        Map<String, String> data = dto.getWechatData() == null ? Collections.emptyMap() : dto.getWechatData();
        try {
            boolean success = weChatService.sendSubscribeMessage(openid, templateId, page, data);
            result.setWechatAttempted(true);
            result.setWechatSuccess(success);
            if (success && weChatProperties.isWechatSubscribeMode() && !weChatProperties.isPersistentTemplate(templateId)
                    && receiver != null && receiver.getId() != null) {
                distUserReminderSettingService.consumeWechatSubscribeAuthorization(receiver.getId(), templateId);
            }
            result.setWechatMessage(success ? "微信订阅消息发送成功" : "微信订阅消息发送失败");
            if (claimedLog != null && !channelStateService.completeWechat(claimedLog.getId(), claimToken, success,
                result.getWechatMessage())) {
                throw new ServiceException("微信订阅消息发送结果保存失败，请核对供应商回执");
            }
        } catch (Exception e) {
            log.error("微信消息发送异常, sceneCode={}, openid={}", sceneConfig.getSceneCode(), openid, e);
            if (claimedLog != null && claimToken != null) {
                channelStateService.markWechatUnknown(claimedLog.getId(), claimToken, e.getMessage());
            }
            result.setWechatAttempted(true);
            result.setWechatSuccess(false);
            result.setWechatMessage(e.getMessage());
        }
    }

    /**
     * 场景配置必须存在，否则说明业务侧发起了一个未定义通知场景。
     */
    private DistMessageNotifySceneDTO resolveSceneConfig(DistMessageNotifyConfigDTO config, String sceneCode) {
        if (StringUtils.isEmpty(sceneCode)) {
            throw new ServiceException("通知场景编码不能为空");
        }
        return config.getSceneConfigs().stream()
            .filter(item -> sceneCode.equals(item.getSceneCode()))
            .findFirst()
            .orElseThrow(() -> new ServiceException("未找到通知场景配置: " + sceneCode));
    }

    /**
     * 微信模板接收资格来自用户提醒设置；未显式限制模板列表时视为该用户接受全部模板。
     */
    private boolean canUserReceiveWechatTemplate(DistUser receiver, String templateId) {
        if (receiver == null || receiver.getId() == null) {
            return weChatProperties.isMockSubscribeMode();
        }
        DistUserReminderSetting setting = distUserReminderSettingService.getOne(Wrappers.<DistUserReminderSetting>lambdaQuery()
            .eq(DistUserReminderSetting::getUserId, receiver.getId())
            .last("limit 1"));
        if (setting == null || !Integer.valueOf(1).equals(setting.getWxSubscribeEnabled())) {
            return false;
        }
        if (weChatProperties.isMockSubscribeMode()) {
            return "mock".equalsIgnoreCase(setting.getWxSubscribeMode());
        }
        if (!weChatProperties.isWechatSubscribeMode() || !"wechat".equalsIgnoreCase(setting.getWxSubscribeMode())) {
            return false;
        }
        List<String> templateIds = splitTemplateIds(setting.getWxTemplateIds());
        return templateIds.isEmpty() || templateIds.contains(templateId);
    }

    private List<String> splitTemplateIds(String templateIds) {
        if (StringUtils.isEmpty(templateIds)) {
            return Collections.emptyList();
        }
        return Arrays.stream(templateIds.split(","))
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .toList();
    }

    /**
     * 先原子占用发送权，再执行外部渠道调用。处理中的记录会在超时后允许重试，失败记录可由 Outbox 再次占用。
     */
    private DistMessageNotifyLog claimDispatchLog(DistMessageNotifyDispatchDTO dto, DistMessageNotifySceneDTO sceneConfig,
                                                  DistUser receiver) {
        validateOutIdLength(dto.getOutId());
        if (!requiresIdempotentClaim(dto)) {
            return null;
        }
        Long receiverUserId = receiver == null ? dto.getReceiverUserId() : receiver.getId();
        int inserted = distMessageNotifyLogMapper.claimDispatchLog(
            sceneConfig.getSceneCode(), sceneConfig.getSceneName(), receiverUserId, dto.getOutId());
        if (inserted != 1 && distMessageNotifyLogMapper.reclaimDispatchLog(
            sceneConfig.getSceneCode(), receiverUserId, dto.getOutId()) != 1) {
            return null;
        }
        DistMessageNotifyLog claimed = distMessageNotifyLogMapper.selectOne(Wrappers.<DistMessageNotifyLog>lambdaQuery()
            .eq(DistMessageNotifyLog::getSceneCode, sceneConfig.getSceneCode())
            .eq(DistMessageNotifyLog::getReceiverUserId, receiverUserId)
            .eq(DistMessageNotifyLog::getOutId, dto.getOutId())
            .last("LIMIT 1"), false);
        if (claimed == null || claimed.getId() == null) {
            throw new ServiceException("通知发送权占用后未找到留痕记录");
        }
        return claimed;
    }

    /** 防止超长业务键在 INSERT IGNORE 时被数据库截断，造成写入成功但按原始键无法回查。 */
    private void validateOutIdLength(String outId) {
        if (outId != null && outId.length() > MAX_OUT_ID_LENGTH) {
            throw new ServiceException("通知业务幂等键长度不能超过" + MAX_OUT_ID_LENGTH + "个字符");
        }
    }

    private DistMessageNotifyLog findDispatchLog(DistMessageNotifyDispatchDTO dto,
                                                  DistMessageNotifySceneDTO sceneConfig,
                                                  DistUser receiver) {
        Long receiverUserId = receiver == null ? dto.getReceiverUserId() : receiver.getId();
        return distMessageNotifyLogMapper.selectOne(Wrappers.<DistMessageNotifyLog>lambdaQuery()
            .eq(DistMessageNotifyLog::getSceneCode, sceneConfig.getSceneCode())
            .eq(DistMessageNotifyLog::getReceiverUserId, receiverUserId)
            .eq(DistMessageNotifyLog::getOutId, dto.getOutId())
            .last("LIMIT 1"), false);
    }

    /**
     * 外部渠道重试不能重新生成、清空或改写已经进入个人收件箱的消息。
     * 首次占位行没有 APP 结果；旧行只要已有结果，就复用首次分发决定的完整快照。
     */
    private boolean restoreInAppResult(DistMessageNotifyDispatchVO result, DistMessageNotifyLog claimedLog) {
        if (claimedLog == null || claimedLog.getAppPushMessage() == null) {
            return false;
        }
        result.setAppPushAttempted(claimedLog.getAppPushAttempted());
        result.setAppPushSuccess(claimedLog.getAppPushSuccess());
        result.setAppPushTitle(claimedLog.getAppPushTitle());
        result.setAppPushContent(claimedLog.getAppPushContent());
        result.setAppPushMessage(claimedLog.getAppPushMessage());
        return true;
    }

    /**
     * Outbox 对部分成功记录重试时，已经成功的短信不能再次调用供应商。
     * 这里把旧日志中的原始结果带入本次结果，最终仍会形成一条完整的最新渠道状态。
     */
    private boolean restoreSuccessfulSmsResult(DistMessageNotifyDispatchVO result, DistMessageNotifyLog claimedLog) {
        if (claimedLog == null || !Boolean.TRUE.equals(claimedLog.getSmsAttempted())
            || !Boolean.TRUE.equals(claimedLog.getSmsSuccess())) {
            return false;
        }
        result.setSmsAttempted(true);
        result.setSmsSuccess(true);
        result.setSmsMessage(claimedLog.getSmsMessage());
        result.setSmsTemplateCode(claimedLog.getSmsTemplateCode());
        result.setSmsCode(claimedLog.getSmsCode());
        result.setSmsBizId(claimedLog.getSmsBizId());
        return true;
    }

    /** 微信订阅消息成功后可能已经消耗一次性授权，重试其他渠道时必须复用成功结果而不是再次发送。 */
    private boolean restoreSuccessfulWechatResult(DistMessageNotifyDispatchVO result, DistMessageNotifyLog claimedLog) {
        if (claimedLog == null || !Boolean.TRUE.equals(claimedLog.getWechatAttempted())
            || !Boolean.TRUE.equals(claimedLog.getWechatSuccess())) {
            return false;
        }
        result.setWechatAttempted(true);
        result.setWechatSuccess(true);
        result.setWechatMessage(claimedLog.getWechatMessage());
        result.setWechatTemplateId(claimedLog.getWechatTemplateId());
        return true;
    }

    private boolean requiresIdempotentClaim(DistMessageNotifyDispatchDTO dto) {
        return dto.getReceiverUserId() != null && StringUtils.isNotEmpty(dto.getOutId());
    }

    /**
     * 占用记录必须最终回写分发结果；如果回写失败则抛出异常，让 Outbox 按租约重试，而不是把 processing 误当成已发送。
     */
    private void persistDispatchLog(DistMessageNotifyDispatchDTO dto, DistMessageNotifyDispatchVO result, DistUser receiver,
                                    Long claimedLogId) {
        DistMessageNotifyLog logEntity = new DistMessageNotifyLog();
        logEntity.setSceneCode(result.getSceneCode());
        logEntity.setSceneName(result.getSceneName());
        logEntity.setReceiverUserId(receiver == null ? dto.getReceiverUserId() : receiver.getId());
        logEntity.setReceiverName(receiver == null ? null : receiver.getRealName());
        logEntity.setReceiverPhone(resolvePhoneNumber(dto, receiver));
        logEntity.setReceiverOpenid(resolveOpenid(dto, receiver));
        logEntity.setOutId(dto.getOutId());
        logEntity.setBusinessTargetType(dto.getBusinessTargetType());
        logEntity.setBusinessOrderId(dto.getBusinessOrderId());
        logEntity.setAppointmentChangeId(dto.getAppointmentChangeId());
        logEntity.setReceiverRole(dto.getReceiverRole());
        logEntity.setAppPushAttempted(result.getAppPushAttempted());
        logEntity.setAppPushSuccess(result.getAppPushSuccess());
        logEntity.setAppPushTitle(result.getAppPushTitle());
        logEntity.setAppPushContent(result.getAppPushContent());
        logEntity.setAppPushMessage(result.getAppPushMessage());
        logEntity.setSmsAttempted(result.getSmsAttempted());
        logEntity.setSmsSuccess(result.getSmsSuccess());
        logEntity.setSmsTemplateCode(result.getSmsTemplateCode());
        logEntity.setSmsCode(result.getSmsCode());
        logEntity.setSmsBizId(result.getSmsBizId());
        logEntity.setSmsMessage(result.getSmsMessage());
        // 模板参数和微信数据都序列化落库，便于后续排查到底发了什么内容。
        logEntity.setSmsParamsJson(writeJson(dto.getSmsTemplateParams()));
        logEntity.setWechatAttempted(result.getWechatAttempted());
        logEntity.setWechatSuccess(result.getWechatSuccess());
        logEntity.setWechatTemplateId(result.getWechatTemplateId());
        logEntity.setWechatPage(dto.getWechatPage());
        logEntity.setWechatMessage(result.getWechatMessage());
        logEntity.setWechatDataJson(writeJson(dto.getWechatData()));
        logEntity.setDispatchStatus(resolveDispatchStatus(result));
        String operator = resolveOperator();
        logEntity.setCreateBy(operator);
        logEntity.setUpdateBy(operator);
        if (claimedLogId == null) {
            distMessageNotifyLogMapper.insert(logEntity);
        } else {
            logEntity.setId(claimedLogId);
            if (distMessageNotifyLogMapper.updateById(logEntity) != 1) {
                throw new ServiceException("更新消息推送留痕失败");
            }
        }
    }

    /**
     * 分发状态按“是否尝试过”和“成功通道数”折算成 skipped/failed/success/partial_success 四态。
     */
    private String resolveDispatchStatus(DistMessageNotifyDispatchVO result) {
        List<Boolean> attempts = Arrays.asList(result.getAppPushAttempted(), result.getSmsAttempted(), result.getWechatAttempted());
        boolean anyAttempted = attempts.stream().anyMatch(Boolean.TRUE::equals);
        if (!anyAttempted) {
            return "skipped";
        }
        List<Boolean> successes = Arrays.asList(result.getAppPushSuccess(), result.getSmsSuccess(), result.getWechatSuccess());
        long successCount = successes.stream().filter(Boolean.TRUE::equals).count();
        if (successCount == 0) {
            return "failed";
        }
        if (successCount == attempts.stream().filter(Boolean.TRUE::equals).count()) {
            return "success";
        }
        return "partial_success";
    }

    private boolean isChannelEnabled(Boolean configEnabled, Boolean sceneEnabled, Boolean globalChannelEnabled, Boolean sceneChannelEnabled) {
        return Boolean.TRUE.equals(configEnabled)
            && Boolean.TRUE.equals(sceneEnabled)
            && Boolean.TRUE.equals(globalChannelEnabled)
            && Boolean.TRUE.equals(sceneChannelEnabled);
    }

    private String resolvePhoneNumber(DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        return StringUtils.isNotEmpty(dto.getPhoneNumber()) ? dto.getPhoneNumber() : (receiver == null ? null : receiver.getPhone());
    }

    private String resolveOpenid(DistMessageNotifyDispatchDTO dto, DistUser receiver) {
        return StringUtils.isNotEmpty(dto.getOpenid()) ? dto.getOpenid() : (receiver == null ? null : receiver.getOpenid());
    }

    private String resolveWechatTemplateId(DistMessageNotifyDispatchDTO dto, DistMessageNotifySceneDTO sceneConfig) {
        if (StringUtils.isNotEmpty(dto.getWechatTemplateId())) {
            return dto.getWechatTemplateId();
        }
        if (StringUtils.isNotEmpty(sceneConfig.getWechatTemplateId())) {
            return sceneConfig.getWechatTemplateId();
        }
        return weChatProperties.getTemplateId(sceneConfig.getSceneCode());
    }

    private String resolveWechatPage(DistMessageNotifyDispatchDTO dto, DistMessageNotifySceneDTO sceneConfig) {
        if (StringUtils.isNotEmpty(dto.getWechatPage())) {
            return dto.getWechatPage();
        }
        if (StringUtils.isNotEmpty(sceneConfig.getWechatPagePath())) {
            return sceneConfig.getWechatPagePath();
        }
        return weChatProperties.getPagePath(sceneConfig.getSceneCode());
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }

    /**
     * 后台铃铛属于若依系统通知通道，不受 App 推送开关影响；但必须服从全局和场景总开关。
     * 文案直接复用当前场景模板，避免后台与业务员、门店端因重复拼接模板而出现内容不一致。
     */
    private void publishBackendNotice(DistMessageNotifyConfigDTO config, DistMessageNotifySceneDTO sceneConfig,
                                      DistMessageNotifyDispatchDTO dto) {
        if (!Boolean.TRUE.equals(config.getConfigEnabled()) || !Boolean.TRUE.equals(sceneConfig.getSceneEnabled())) {
            return;
        }
        // 系统公告本身已经是 sys_notice，只需要向 App 收件人分发，不能再创建一条重复的后台公告。
        if ("system_announcement".equals(sceneConfig.getSceneCode())) {
            return;
        }
        sysBusinessNoticeBridgeService.publish(sceneConfig.getSceneCode(), dto.getOutId(),
            renderTemplate(sceneConfig.getAppPushTitleTemplate(), dto.getAppPushTemplateParams()),
            renderTemplate(sceneConfig.getAppPushContentTemplate(), dto.getAppPushTemplateParams()));
    }

    /** 定时任务和事务提交回调没有登录上下文，留痕统一使用 system，避免消息已发送但站内日志写入失败。 */
    /**
     * Scheduled outbox consumers have no authenticated principal. User id 0 explicitly records an automated workflow
     * and avoids attributing a system state transition to the super administrator.
     */
    private Long resolveProcessOperatorUserId() {
        try {
            return SecurityUtils.getUserId();
        } catch (Exception exception) {
            return 0L;
        }
    }

    private String resolveOperator() {
        try {
            return SecurityUtils.getUsername();
        } catch (Exception exception) {
            return "system";
        }
    }

    /**
     * 站内模板只支持显式的 {key} 占位符替换。未提供变量时保留原占位符，
     * 便于配置人员发现模板与业务参数不匹配，而不是悄然把关键信息替换成空字符串。
     */
    private String renderTemplate(String template, Map<String, String> templateParams) {
        if (StringUtils.isEmpty(template) || templateParams == null || templateParams.isEmpty()) {
            return template;
        }
        String rendered = template;
        for (Map.Entry<String, String> entry : templateParams.entrySet()) {
            if (StringUtils.isNotEmpty(entry.getKey()) && entry.getValue() != null) {
                rendered = rendered.replace("{" + entry.getKey() + "}", entry.getValue());
            }
        }
        return rendered;
    }

    private Long parseLong(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
