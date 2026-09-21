package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.DistMaintenanceAppointmentChange;
import com.ruoyi.server.entity.domain.DistMaintenanceOrder;
import com.ruoyi.server.entity.domain.DistServiceTechnician;
import com.ruoyi.server.entity.dto.MaintenanceAppointmentChangeCreateDTO;
import com.ruoyi.server.entity.dto.MaintenanceAppointmentChangeDecisionDTO;
import com.ruoyi.server.entity.vo.MaintenanceAppointmentChangeVO;
import com.ruoyi.server.enums.MaintenanceOrderStatus;
import com.ruoyi.server.mapper.DistMaintenanceAppointmentChangeMapper;
import com.ruoyi.server.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 上门维保预约改期状态机。
 *
 * <p>车主、技师和后台都只能通过本服务改变改期记录。订单正式预约时间与申请状态在同一事务中更新，
 * 通知只写 Outbox，避免短信已经发出但业务事务随后回滚。</p>
 */
@Service
@RequiredArgsConstructor
public class MaintenanceAppointmentChangeService {
    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_TECHNICIAN = "TECHNICIAN";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPLIED = "APPLIED";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_WITHDRAWN = "WITHDRAWN";
    public static final String STATUS_EXPIRED = "EXPIRED";
    public static final String SCENE_CODE = "maintenance_appointment_change";
    public static final String EVENT_NOTIFICATION = "MAINTENANCE_APPOINTMENT_CHANGE_NOTIFICATION";
    private static final int ACTIVE_MARKER = 1;

    private final DistMaintenanceAppointmentChangeMapper changeMapper;
    private final DistMaintenanceOrderMapper orderMapper;
    private final IDistServiceTechnicianService technicianService;
    private final MaintenanceAppointmentPolicy appointmentPolicy;
    private final IBusinessOutboxService outboxService;
    private final DistMessageNotifyService messageNotifyService;
    private final ObjectMapper objectMapper;

    /** 代理消息是旁路能力，不应影响车主、技师改期通知的既有投递链路。 */
    @Autowired(required = false)
    private AgentNotificationService agentNotificationService;

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO createByOwner(Long userId, Long orderId,
                                                         MaintenanceAppointmentChangeCreateDTO dto) {
        DistMaintenanceOrder order = requireOwnerOrderForUpdate(userId, orderId);
        expirePendingForOrder(order);
        LocalDateTime proposedStart = validateCreate(dto, order);
        MaintenanceOrderStatus status = MaintenanceOrderStatus.fromCode(order.getOrderStatus());
        if (status == MaintenanceOrderStatus.WAITING) {
            return applyDirectOwnerChange(order, userId, dto, proposedStart);
        }
        if (status != MaintenanceOrderStatus.ACCEPTED) {
            throw new ServiceException("当前订单状态不允许修改预约时间");
        }
        DistMaintenanceAppointmentChange change = insertPending(order, ROLE_OWNER, userId, dto, proposedStart);
        Long technicianUserId = resolveTechnicianUserId(order.getTechnicianId());
        if (technicianUserId == null) {
            throw new ServiceException("订单尚未关联可确认改期的技师");
        }
        enqueue(change, order, "CREATED", List.of(new Receiver(technicianUserId, ROLE_TECHNICIAN)));
        return MaintenanceAppointmentChangeVO.from(change);
    }

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO createByTechnician(Long userId, Long orderId,
                                                              MaintenanceAppointmentChangeCreateDTO dto) {
        DistMaintenanceOrder order = requireTechnicianOrderForUpdate(userId, orderId);
        expirePendingForOrder(order);
        LocalDateTime proposedStart = validateCreate(dto, order);
        if (MaintenanceOrderStatus.fromCode(order.getOrderStatus()) != MaintenanceOrderStatus.ACCEPTED) {
            throw new ServiceException("仅已接单且未开始服务的维保订单可以申请改期");
        }
        DistMaintenanceAppointmentChange change = insertPending(order, ROLE_TECHNICIAN, userId, dto, proposedStart);
        enqueue(change, order, "CREATED", List.of(new Receiver(order.getUserId(), ROLE_OWNER)));
        return MaintenanceAppointmentChangeVO.from(change);
    }

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO decideByOwner(Long userId, Long orderId, Long changeId,
                                                         MaintenanceAppointmentChangeDecisionDTO dto) {
        DistMaintenanceOrder order = requireOwnerOrderForUpdate(userId, orderId);
        return decide(order, userId, ROLE_OWNER, changeId, dto);
    }

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO decideByTechnician(Long userId, Long orderId, Long changeId,
                                                              MaintenanceAppointmentChangeDecisionDTO dto) {
        DistMaintenanceOrder order = requireTechnicianOrderForUpdate(userId, orderId);
        return decide(order, userId, ROLE_TECHNICIAN, changeId, dto);
    }

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO withdrawByOwner(Long userId, Long orderId, Long changeId) {
        return withdraw(requireOwnerOrderForUpdate(userId, orderId), userId, ROLE_OWNER, changeId);
    }

    @Transactional(rollbackFor = Exception.class)
    public MaintenanceAppointmentChangeVO withdrawByTechnician(Long userId, Long orderId, Long changeId) {
        return withdraw(requireTechnicianOrderForUpdate(userId, orderId), userId, ROLE_TECHNICIAN, changeId);
    }

    public List<MaintenanceAppointmentChangeVO> listByOwner(Long userId, Long orderId) {
        requireOwnerOrder(userId, orderId);
        return listRaw(orderId).stream().map(MaintenanceAppointmentChangeVO::from).toList();
    }

    public List<MaintenanceAppointmentChangeVO> listByTechnician(Long userId, Long orderId) {
        requireTechnicianOrder(userId, orderId);
        return listRaw(orderId).stream().map(MaintenanceAppointmentChangeVO::from).toList();
    }

    public List<MaintenanceAppointmentChangeVO> listForAdmin(Long orderId) {
        requireOrder(orderId);
        return listRaw(orderId).stream().map(MaintenanceAppointmentChangeVO::from).toList();
    }

    public MaintenanceAppointmentChangeVO getPending(Long orderId) {
        return MaintenanceAppointmentChangeVO.from(findPending(orderId));
    }

    /** 定时状态推进使用的非抛错判断；调用前会先处理已经到期的申请。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean hasPending(Long orderId) {
        DistMaintenanceOrder order = requireOrderForUpdate(orderId);
        expirePendingForOrder(order);
        return findPending(orderId) != null;
    }

    /** 批量装配订单列表，避免列表逐单查询当前申请。 */
    public Map<Long, MaintenanceAppointmentChangeVO> mapPending(Collection<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, MaintenanceAppointmentChangeVO> result = new LinkedHashMap<>();
        changeMapper.selectList(new LambdaQueryWrapper<DistMaintenanceAppointmentChange>()
                .in(DistMaintenanceAppointmentChange::getOrderId, new LinkedHashSet<>(orderIds))
                .eq(DistMaintenanceAppointmentChange::getChangeStatus, STATUS_PENDING)
                .eq(DistMaintenanceAppointmentChange::getActiveMarker, ACTIVE_MARKER))
            .forEach(item -> result.put(item.getOrderId(), MaintenanceAppointmentChangeVO.from(item)));
        return result;
    }

    /** 开工和后台推进前统一阻断仍待对方确认的申请。 */
    @Transactional(rollbackFor = Exception.class)
    public void assertNoPending(Long orderId) {
        DistMaintenanceOrder order = requireOrderForUpdate(orderId);
        expirePendingForOrder(order);
        if (findPending(orderId) != null) {
            throw new ServiceException("当前订单存在待确认的改期申请，请先处理后再开始服务");
        }
    }

    /**
     * 订单状态推进使用的协调锁。调用方拿到的是锁定后的最新订单快照，不能继续使用锁定前查询出的旧预约时间。
     */
    @Transactional(rollbackFor = Exception.class)
    public DistMaintenanceOrder lockOrderForChangeCoordination(Long orderId) {
        return requireOrderForUpdate(orderId);
    }

    /** 订单取消后申请失去业务基础，统一转为 EXPIRED 并通知双方。 */
    @Transactional(rollbackFor = Exception.class)
    public void expireForCancelledOrder(Long orderId) {
        DistMaintenanceOrder order = requireOrderForUpdate(orderId);
        DistMaintenanceAppointmentChange pending = findPending(orderId);
        if (pending != null) {
            expireOne(pending, order, "ORDER_CANCELLED");
        }
    }

    @Scheduled(fixedDelayString = "${dist.maintenance.appointment-change-expire-ms:60000}")
    @Transactional(rollbackFor = Exception.class)
    public void expireDueChanges() {
        LocalDateTime now = LocalDateTime.now();
        List<DistMaintenanceAppointmentChange> due = changeMapper.selectList(
            new LambdaQueryWrapper<DistMaintenanceAppointmentChange>()
                .eq(DistMaintenanceAppointmentChange::getChangeStatus, STATUS_PENDING)
                .eq(DistMaintenanceAppointmentChange::getActiveMarker, ACTIVE_MARKER)
                .le(DistMaintenanceAppointmentChange::getExpireTime, now)
                .orderByAsc(DistMaintenanceAppointmentChange::getExpireTime)
                .last("LIMIT 200"));
        for (DistMaintenanceAppointmentChange change : due) {
            DistMaintenanceOrder order = orderMapper.selectByIdForUpdate(change.getOrderId());
            if (order != null && "0".equals(order.getDelFlag())) {
                expireOne(change, order, "DEADLINE_REACHED");
            }
        }
    }

    /** Outbox 提交后消费：站内消息固定生成，外部短信按配置尝试，失败只保留在投递日志。 */
    public void dispatchNotificationFromOutbox(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long receiverUserId = payload.path("receiverUserId").asLong(0L);
        long orderId = payload.path("orderId").asLong(0L);
        long changeId = payload.path("changeId").asLong(0L);
        String receiverRole = payload.path("receiverRole").asText(null);
        String outId = payload.path("outId").asText(null);
        if (receiverUserId <= 0 || orderId <= 0 || changeId <= 0 || outId == null || receiverRole == null) {
            throw new ServiceException("维保改期通知事件缺少关键字段");
        }
        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = payload.path("templateParams");
        if (paramsNode.isObject()) {
            paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        }
        messageNotifyService.dispatchMandatoryInAppAndOptionalSmsFromOutbox(
            SCENE_CODE, receiverUserId, outId, "MAINTENANCE_ORDER", orderId, changeId, receiverRole, params);
        if (agentNotificationService != null) {
            DistMaintenanceOrder order = orderMapper.selectById(orderId);
            agentNotificationService.dispatchForStoreFromOutbox(SCENE_CODE,
                order == null ? null : order.getStoreId(), outId, params, "MAINTENANCE_ORDER", orderId);
        }
    }

    private MaintenanceAppointmentChangeVO applyDirectOwnerChange(
        DistMaintenanceOrder order, Long userId, MaintenanceAppointmentChangeCreateDTO dto, LocalDateTime proposedStart
    ) {
        if (findPending(order.getId()) != null) {
            throw new ServiceException("当前订单已有待确认的改期申请");
        }
        DistMaintenanceAppointmentChange change = baseChange(order, ROLE_OWNER, userId, dto)
            .setChangeStatus(STATUS_APPLIED)
            .setResponderUserId(userId)
            .setResponseTime(LocalDateTime.now())
            .setExpireTime(proposedStart)
            .setActiveMarker(null);
        if (changeMapper.insert(change) != 1) {
            throw new ServiceException("保存改期记录失败");
        }
        LambdaUpdateWrapper<DistMaintenanceOrder> update = originalOrderUpdate(order)
            .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.WAITING.getCode())
            .set(DistMaintenanceOrder::getAppointmentDate, dto.getAppointmentDate())
            .set(DistMaintenanceOrder::getAppointmentTime, dto.getAppointmentTime().trim());
        if (orderMapper.update(null, update) != 1) {
            throw new ServiceException("订单预约时间已变化，请刷新后重试");
        }
        Long technicianUserId = resolveTechnicianUserId(order.getTechnicianId());
        if (technicianUserId != null) {
            enqueue(change, order, "APPLIED", List.of(new Receiver(technicianUserId, ROLE_TECHNICIAN)));
        }
        return MaintenanceAppointmentChangeVO.from(change);
    }

    private DistMaintenanceAppointmentChange insertPending(
        DistMaintenanceOrder order, String proposerRole, Long proposerUserId,
        MaintenanceAppointmentChangeCreateDTO dto, LocalDateTime proposedStart
    ) {
        if (findPending(order.getId()) != null) {
            throw new ServiceException("当前订单已有待确认的改期申请");
        }
        LocalDateTime originalStart = appointmentPolicy.parseExisting(
            order.getAppointmentDate(), order.getAppointmentTime());
        if (originalStart == null) {
            throw new ServiceException("订单原预约时间无效，请联系售后处理");
        }
        LocalDateTime expireTime = originalStart.isBefore(proposedStart) ? originalStart : proposedStart;
        if (!expireTime.isAfter(LocalDateTime.now())) {
            throw new ServiceException("改期确认截止时间已过，请重新选择预约时段");
        }
        DistMaintenanceAppointmentChange change = baseChange(order, proposerRole, proposerUserId, dto)
            .setChangeStatus(STATUS_PENDING).setExpireTime(expireTime).setActiveMarker(ACTIVE_MARKER);
        try {
            if (changeMapper.insert(change) != 1) {
                throw new ServiceException("保存改期申请失败");
            }
        } catch (DuplicateKeyException exception) {
            throw new ServiceException("当前订单已有待确认的改期申请");
        }
        return change;
    }

    private MaintenanceAppointmentChangeVO decide(
        DistMaintenanceOrder order, Long userId, String actorRole, Long changeId,
        MaintenanceAppointmentChangeDecisionDTO dto
    ) {
        DistMaintenanceAppointmentChange change = requirePending(order.getId(), changeId);
        if (Objects.equals(change.getProposerUserId(), userId) || actorRole.equals(change.getProposerRole())) {
            throw new ServiceException("改期申请只能由对方确认或拒绝");
        }
        if (change.getExpireTime() == null || !change.getExpireTime().isAfter(LocalDateTime.now())) {
            expireOne(change, order, "DEADLINE_REACHED");
            return MaintenanceAppointmentChangeVO.from(requireChange(order.getId(), changeId));
        }
        String decision = dto == null || dto.getDecision() == null ? "" : dto.getDecision().trim().toUpperCase();
        if (!STATUS_APPROVED.equals(decision) && !STATUS_REJECTED.equals(decision)) {
            throw new ServiceException("处理结果仅支持 APPROVED 或 REJECTED");
        }
        String reason = dto == null || dto.getReason() == null ? null : dto.getReason().trim();
        if (STATUS_REJECTED.equals(decision) && (reason == null || reason.isBlank())) {
            throw new ServiceException("拒绝改期时必须填写原因");
        }
        if (STATUS_APPROVED.equals(decision)) {
            LambdaUpdateWrapper<DistMaintenanceOrder> orderUpdate = originalOrderUpdate(order)
                .eq(DistMaintenanceOrder::getOrderStatus, MaintenanceOrderStatus.ACCEPTED.getCode())
                .set(DistMaintenanceOrder::getAppointmentDate, change.getProposedAppointmentDate())
                .set(DistMaintenanceOrder::getAppointmentTime, change.getProposedAppointmentTime());
            if (orderMapper.update(null, orderUpdate) != 1) {
                throw new ServiceException("订单预约时间、状态或技师已变化，请刷新后重试");
            }
        }
        int rows = changeMapper.update(null, terminalChangeUpdate(change, decision, userId, reason));
        if (rows != 1) {
            throw new ServiceException("改期申请已被处理，请刷新后重试");
        }
        change = requireChange(order.getId(), changeId);
        enqueueBoth(change, order, decision);
        return MaintenanceAppointmentChangeVO.from(change);
    }

    private MaintenanceAppointmentChangeVO withdraw(
        DistMaintenanceOrder order, Long userId, String actorRole, Long changeId
    ) {
        DistMaintenanceAppointmentChange change = requirePending(order.getId(), changeId);
        if (!Objects.equals(change.getProposerUserId(), userId) || !actorRole.equals(change.getProposerRole())) {
            throw new ServiceException("仅改期发起人可以撤回申请");
        }
        if (change.getExpireTime() == null || !change.getExpireTime().isAfter(LocalDateTime.now())) {
            expireOne(change, order, "DEADLINE_REACHED");
            return MaintenanceAppointmentChangeVO.from(requireChange(order.getId(), changeId));
        }
        if (changeMapper.update(null, terminalChangeUpdate(change, STATUS_WITHDRAWN, userId, null)) != 1) {
            throw new ServiceException("改期申请已被处理，请刷新后重试");
        }
        change = requireChange(order.getId(), changeId);
        enqueueBoth(change, order, STATUS_WITHDRAWN);
        return MaintenanceAppointmentChangeVO.from(change);
    }

    private void expirePendingForOrder(DistMaintenanceOrder order) {
        DistMaintenanceAppointmentChange pending = findPending(order.getId());
        if (pending != null && (pending.getExpireTime() == null
            || !pending.getExpireTime().isAfter(LocalDateTime.now()))) {
            expireOne(pending, order, "DEADLINE_REACHED");
        }
    }

    private void expireOne(DistMaintenanceAppointmentChange change, DistMaintenanceOrder order, String reason) {
        if (changeMapper.update(null, terminalChangeUpdate(change, STATUS_EXPIRED, null, reason)) == 1) {
            DistMaintenanceAppointmentChange expired = requireChange(order.getId(), change.getId());
            enqueueBoth(expired, order, STATUS_EXPIRED);
        }
    }

    private void enqueueBoth(DistMaintenanceAppointmentChange change, DistMaintenanceOrder order, String event) {
        List<Receiver> receivers = new ArrayList<>();
        receivers.add(new Receiver(order.getUserId(), ROLE_OWNER));
        Long technicianUserId = resolveTechnicianUserId(order.getTechnicianId());
        if (technicianUserId != null) {
            receivers.add(new Receiver(technicianUserId, ROLE_TECHNICIAN));
        }
        enqueue(change, order, event, receivers);
    }

    private void enqueue(DistMaintenanceAppointmentChange change, DistMaintenanceOrder order,
                         String event, List<Receiver> receivers) {
        for (Receiver receiver : receivers) {
            if (receiver.userId() == null) {
                continue;
            }
            String outId = "maintenance-change:" + change.getId() + ":" + event.toLowerCase()
                + ":" + receiver.userId();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("receiverUserId", receiver.userId());
            payload.put("receiverRole", receiver.role());
            payload.put("orderId", order.getId());
            payload.put("changeId", change.getId());
            payload.put("outId", outId);
            payload.put("templateParams", Map.of(
                "orderNo", order.getOrderNo() == null ? "-" : order.getOrderNo(),
                "changeStatus", change.getChangeStatus(),
                "originalDate", String.valueOf(change.getOriginalAppointmentDate()),
                "originalTime", change.getOriginalAppointmentTime(),
                "proposedDate", String.valueOf(change.getProposedAppointmentDate()),
                "proposedTime", change.getProposedAppointmentTime()));
            outboxService.append("maintenance_appointment_change", change.getId(), EVENT_NOTIFICATION,
                outId, payload);
        }
    }

    private LocalDateTime validateCreate(MaintenanceAppointmentChangeCreateDTO dto, DistMaintenanceOrder order) {
        if (dto == null || dto.getReason() == null || dto.getReason().trim().isEmpty()) {
            throw new ServiceException("改期原因不能为空");
        }
        LocalDateTime proposedStart = appointmentPolicy.validateChange(dto.getAppointmentDate(), dto.getAppointmentTime());
        if (Objects.equals(order.getAppointmentDate(), dto.getAppointmentDate())
            && Objects.equals(order.getAppointmentTime(), dto.getAppointmentTime().trim())) {
            throw new ServiceException("拟改预约时间与当前预约时间相同");
        }
        return proposedStart;
    }

    private DistMaintenanceAppointmentChange baseChange(
        DistMaintenanceOrder order, String proposerRole, Long proposerUserId,
        MaintenanceAppointmentChangeCreateDTO dto
    ) {
        return new DistMaintenanceAppointmentChange()
            .setOrderId(order.getId()).setProposerRole(proposerRole).setProposerUserId(proposerUserId)
            .setOriginalAppointmentDate(order.getAppointmentDate())
            .setOriginalAppointmentTime(order.getAppointmentTime())
            .setProposedAppointmentDate(dto.getAppointmentDate())
            .setProposedAppointmentTime(dto.getAppointmentTime().trim())
            .setChangeReason(dto.getReason().trim());
    }

    private LambdaUpdateWrapper<DistMaintenanceOrder> originalOrderUpdate(DistMaintenanceOrder order) {
        LambdaUpdateWrapper<DistMaintenanceOrder> update = new LambdaUpdateWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getId, order.getId())
            .eq(DistMaintenanceOrder::getAppointmentDate, order.getAppointmentDate())
            .eq(DistMaintenanceOrder::getAppointmentTime, order.getAppointmentTime());
        if (order.getTechnicianId() == null) {
            update.isNull(DistMaintenanceOrder::getTechnicianId);
        } else {
            update.eq(DistMaintenanceOrder::getTechnicianId, order.getTechnicianId());
        }
        return update;
    }

    private LambdaUpdateWrapper<DistMaintenanceAppointmentChange> terminalChangeUpdate(
        DistMaintenanceAppointmentChange change, String status, Long responderUserId, String reason
    ) {
        return new LambdaUpdateWrapper<DistMaintenanceAppointmentChange>()
            .eq(DistMaintenanceAppointmentChange::getId, change.getId())
            .eq(DistMaintenanceAppointmentChange::getOrderId, change.getOrderId())
            .eq(DistMaintenanceAppointmentChange::getChangeStatus, STATUS_PENDING)
            .eq(DistMaintenanceAppointmentChange::getActiveMarker, ACTIVE_MARKER)
            .set(DistMaintenanceAppointmentChange::getChangeStatus, status)
            .set(DistMaintenanceAppointmentChange::getResponderUserId, responderUserId)
            .set(DistMaintenanceAppointmentChange::getResponseReason, reason)
            .set(DistMaintenanceAppointmentChange::getResponseTime, LocalDateTime.now())
            .set(DistMaintenanceAppointmentChange::getActiveMarker, null);
    }

    private DistMaintenanceOrder requireOwnerOrder(Long userId, Long orderId) {
        DistMaintenanceOrder order = requireOrder(orderId);
        if (!Objects.equals(order.getUserId(), userId)) {
            throw new ServiceException("维保订单不存在或无权操作");
        }
        return order;
    }

    private DistMaintenanceOrder requireOwnerOrderForUpdate(Long userId, Long orderId) {
        DistMaintenanceOrder order = requireOrderForUpdate(orderId);
        if (!Objects.equals(order.getUserId(), userId)) {
            throw new ServiceException("维保订单不存在或无权操作");
        }
        return order;
    }

    private DistMaintenanceOrder requireTechnicianOrder(Long userId, Long orderId) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        DistMaintenanceOrder order = requireOrder(orderId);
        if (!Objects.equals(order.getTechnicianId(), technician.getId())) {
            throw new ServiceException("维保订单不存在或不属于当前技师");
        }
        return order;
    }

    private DistMaintenanceOrder requireTechnicianOrderForUpdate(Long userId, Long orderId) {
        DistServiceTechnician technician = technicianService.requireApprovedByUserId(userId);
        DistMaintenanceOrder order = requireOrderForUpdate(orderId);
        if (!Objects.equals(order.getTechnicianId(), technician.getId())) {
            throw new ServiceException("维保订单不存在或不属于当前技师");
        }
        return order;
    }

    private DistMaintenanceOrder requireOrder(Long orderId) {
        DistMaintenanceOrder order = orderMapper.selectById(orderId);
        if (order == null || !"0".equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    private DistMaintenanceOrder requireOrderForUpdate(Long orderId) {
        DistMaintenanceOrder order = orderMapper.selectByIdForUpdate(orderId);
        if (order == null || !"0".equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        return order;
    }

    private DistMaintenanceAppointmentChange requirePending(Long orderId, Long changeId) {
        DistMaintenanceAppointmentChange change = requireChange(orderId, changeId);
        if (!STATUS_PENDING.equals(change.getChangeStatus()) || !Integer.valueOf(ACTIVE_MARKER).equals(change.getActiveMarker())) {
            throw new ServiceException("改期申请已处理或不存在");
        }
        return change;
    }

    private DistMaintenanceAppointmentChange requireChange(Long orderId, Long changeId) {
        DistMaintenanceAppointmentChange change = changeMapper.selectOne(
            new LambdaQueryWrapper<DistMaintenanceAppointmentChange>()
                .eq(DistMaintenanceAppointmentChange::getId, changeId)
                .eq(DistMaintenanceAppointmentChange::getOrderId, orderId)
                .last("LIMIT 1"));
        if (change == null) {
            throw new ServiceException("改期申请不存在");
        }
        return change;
    }

    private DistMaintenanceAppointmentChange findPending(Long orderId) {
        return changeMapper.selectOne(new LambdaQueryWrapper<DistMaintenanceAppointmentChange>()
            .eq(DistMaintenanceAppointmentChange::getOrderId, orderId)
            .eq(DistMaintenanceAppointmentChange::getChangeStatus, STATUS_PENDING)
            .eq(DistMaintenanceAppointmentChange::getActiveMarker, ACTIVE_MARKER)
            .last("LIMIT 1"));
    }

    private List<DistMaintenanceAppointmentChange> listRaw(Long orderId) {
        return changeMapper.selectList(new LambdaQueryWrapper<DistMaintenanceAppointmentChange>()
            .eq(DistMaintenanceAppointmentChange::getOrderId, orderId)
            .orderByDesc(DistMaintenanceAppointmentChange::getId));
    }

    private Long resolveTechnicianUserId(Long technicianId) {
        if (technicianId == null) {
            return null;
        }
        DistServiceTechnician technician = technicianService.getById(technicianId);
        return technician == null ? null : technician.getUserId();
    }

    private record Receiver(Long userId, String role) {
    }
}
