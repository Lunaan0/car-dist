package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.BusinessOutbox;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarOrderRepaymentRecord;
import com.ruoyi.server.entity.dto.RepaymentRecipientUpdateDTO;
import com.ruoyi.server.entity.dto.RepaymentReminderActionDTO;
import com.ruoyi.server.entity.dto.RepaymentReminderQueryDTO;
import com.ruoyi.server.entity.vo.DistMessageNotifyDispatchVO;
import com.ruoyi.server.entity.vo.RepaymentNotificationLogVO;
import com.ruoyi.server.entity.vo.RepaymentReminderVO;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarOrderRepaymentRecordMapper;
import com.ruoyi.server.mapper.RepaymentReminderMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 金融部人工维护公司月供逾期事实和客户提醒。 */
@Service
@RequiredArgsConstructor
public class RepaymentReminderService {
    /** 兼容已经入队的历史逾期提醒事件，不能改名或移除。 */
    public static final String EVENT_NOTIFICATION = "REPAYMENT_OVERDUE_NOTIFICATION";
    /** 到期前人工提醒使用独立事件，避免与逾期催收语义混用。 */
    public static final String EVENT_DUE_NOTIFICATION = "REPAYMENT_DUE_NOTIFICATION";
    private static final String OVERDUE_SCENE_CODE = "repayment_overdue";
    private static final String DUE_SCENE_CODE = "repayment_due_reminder";
    private static final String RECIPIENT_COMPANY = "company";
    private static final Set<String> ACTIVE_FINANCE_STATUSES = Set.of("funded", "repaying");
    private static final String LIST_PERMISSION = "dist:repaymentReminder:list";
    private static final String QUERY_PERMISSION = "dist:repaymentReminder:query";
    private static final String POLICY_PERMISSION = "dist:repaymentReminder:policy";
    private static final String OVERDUE_PERMISSION = "dist:repaymentReminder:overdue";
    private static final String REMIND_PERMISSION = "dist:repaymentReminder:remind";
    private static final String ACTION_MARK_OVERDUE = "mark_overdue";
    private static final String ACTION_CANCEL_OVERDUE = "cancel_overdue";
    private static final String ACTION_REMIND_AGAIN = "remind_again";
    private static final String ACTION_REMIND_BEFORE_DUE = "remind_before_due";

    private final RepaymentReminderMapper reminderMapper;
    private final CarOrderRepaymentRecordMapper repaymentRecordMapper;
    private final CarFinanceCaseMapper financeCaseMapper;
    private final DepartmentTaskScopePolicy scopePolicy;
    private final IBusinessOutboxService outboxService;
    private final DistMessageNotifyService messageNotifyService;
    private final ObjectMapper objectMapper;

    /** 代理端提醒是独立旁路；代理通知 Bean 不可用时仍保持车主还款提醒正常投递。 */
    @Autowired(required = false)
    private AgentNotificationService agentNotificationService;

    public IPage<RepaymentReminderVO> list(RepaymentReminderQueryDTO queryDTO) {
        RepaymentReminderQueryDTO query = queryDTO == null ? new RepaymentReminderQueryDTO() : queryDTO;
        int pageNum = query.getPageNum() == null ? 1 : Math.max(1, query.getPageNum());
        int pageSize = query.getPageSize() == null ? 20 : Math.max(1, Math.min(100, query.getPageSize()));
        ScopeArguments scope = currentScope(LIST_PERMISSION);
        return reminderMapper.selectPage(new Page<>(pageNum, pageSize), query,
            scope.type(), scope.userId(), scope.handlerIds());
    }

    /**
     * 返回订单的完整还款计划。主列表只显示当前最需要处理的一期，展开后的期次仍保持各自的
     * 记录 ID 和版本号，避免把后续期次误当作前序欠款来操作。
     */
    public List<RepaymentReminderVO> orderPeriods(Long financeCaseId) {
        if (financeCaseId == null) {
            throw new ServiceException("金融档案不存在");
        }
        ScopeArguments scope = currentScope(LIST_PERMISSION);
        return reminderMapper.selectOrderPeriods(financeCaseId,
            scope.type(), scope.userId(), scope.handlerIds());
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRecipient(Long financeCaseId, RepaymentRecipientUpdateDTO dto) {
        CarFinanceCase financeCase = requireLockedCase(financeCaseId, POLICY_PERMISSION);
        String recipient = dto.getRepaymentRecipientType().trim();
        if (recipient.equals(financeCase.getRepaymentRecipientType())) {
            return;
        }
        if ("bank".equals(recipient)) {
            Long overdueCount = repaymentRecordMapper.selectCount(new LambdaQueryWrapper<CarOrderRepaymentRecord>()
                .eq(CarOrderRepaymentRecord::getOrderId, financeCase.getOrderId())
                .eq(CarOrderRepaymentRecord::getStatus, "overdue"));
            if (overdueCount != null && overdueCount > 0L) {
                throw new ServiceException("该贷款仍有已逾期期次，请先逐期解除逾期再改为银行还款");
            }
        }
        if (financeCaseMapper.update(null, new LambdaUpdateWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getId, financeCaseId)
            .eq(CarFinanceCase::getRepaymentRecipientType, financeCase.getRepaymentRecipientType())
            .set(CarFinanceCase::getRepaymentRecipientType, recipient)
            .set(CarFinanceCase::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("还款对象已被其他人员修改，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public RepaymentReminderVO markOverdue(Long recordId, RepaymentReminderActionDTO dto) {
        LockedRepayment locked = requireLockedRepayment(recordId, OVERDUE_PERMISSION);
        CarOrderRepaymentRecord record = locked.record();
        CarFinanceCase financeCase = locked.financeCase();
        if (isRepeatedAction(recordId, dto.getRequestId(), ACTION_MARK_OVERDUE)) {
            return requireVisibleRecord(recordId, OVERDUE_PERMISSION);
        }
        assertVersion(record, dto.getVersion());
        if (!RECIPIENT_COMPANY.equals(financeCase.getRepaymentRecipientType())) {
            throw new ServiceException("银行还款期次不能标记逾期");
        }
        if (!ACTIVE_FINANCE_STATUSES.contains(financeCase.getStatus())) {
            throw new ServiceException("贷款未处于还款中或已经结清");
        }
        if (record.getDueDate() == null || !record.getDueDate().isBefore(LocalDate.now())) {
            throw new ServiceException("仅应还日早于今天的期次可以标记逾期");
        }
        if (!"unpaid".equals(record.getStatus())) {
            throw new ServiceException("仅待还期次可以标记逾期");
        }
        LocalDateTime now = LocalDateTime.now();
        int reminderCount = safeCount(record.getReminderCount()) + 1;
        updateRecord(record, "unpaid", dto, update -> update
            .set(CarOrderRepaymentRecord::getStatus, "overdue")
            .set(CarOrderRepaymentRecord::getOverdueReason, dto.getReason().trim())
            .set(CarOrderRepaymentRecord::getOverdueMarkedBy, SecurityUtils.getUserId())
            .set(CarOrderRepaymentRecord::getOverdueMarkedTime, now)
            .set(CarOrderRepaymentRecord::getReminderCount, reminderCount)
            .set(CarOrderRepaymentRecord::getLastReminderTime, now));
        recordManualAction(recordId, dto, ACTION_MARK_OVERDUE, "overdue", now);
        appendNotification(record, financeCase, dto.getRequestId(), OVERDUE_PERMISSION,
            OVERDUE_SCENE_CODE, EVENT_NOTIFICATION, "repayment-overdue");
        return requireVisibleRecord(recordId, OVERDUE_PERMISSION);
    }

    @Transactional(rollbackFor = Exception.class)
    public RepaymentReminderVO cancelOverdue(Long recordId, RepaymentReminderActionDTO dto) {
        LockedRepayment locked = requireLockedRepayment(recordId, OVERDUE_PERMISSION);
        CarOrderRepaymentRecord record = locked.record();
        if (isRepeatedAction(recordId, dto.getRequestId(), ACTION_CANCEL_OVERDUE)) {
            return requireVisibleRecord(recordId, OVERDUE_PERMISSION);
        }
        assertVersion(record, dto.getVersion());
        if (!"overdue".equals(record.getStatus())) {
            throw new ServiceException("仅已逾期期次可以解除逾期");
        }
        updateRecord(record, "overdue", dto, update -> update
            .set(CarOrderRepaymentRecord::getStatus, "unpaid")
            .set(CarOrderRepaymentRecord::getOverdueReason, null)
            .set(CarOrderRepaymentRecord::getOverdueMarkedBy, null)
            .set(CarOrderRepaymentRecord::getOverdueMarkedTime, null)
            .set(CarOrderRepaymentRecord::getRemark, "解除逾期：" + dto.getReason().trim()));
        recordManualAction(recordId, dto, ACTION_CANCEL_OVERDUE, "unpaid", LocalDateTime.now());
        return requireVisibleRecord(recordId, OVERDUE_PERMISSION);
    }

    @Transactional(rollbackFor = Exception.class)
    public RepaymentReminderVO remindAgain(Long recordId, RepaymentReminderActionDTO dto) {
        LockedRepayment locked = requireLockedRepayment(recordId, REMIND_PERMISSION);
        CarOrderRepaymentRecord record = locked.record();
        CarFinanceCase financeCase = locked.financeCase();
        if (isRepeatedAction(recordId, dto.getRequestId(), ACTION_REMIND_AGAIN)) {
            return requireVisibleRecord(recordId, REMIND_PERMISSION);
        }
        assertVersion(record, dto.getVersion());
        if (!RECIPIENT_COMPANY.equals(financeCase.getRepaymentRecipientType()) || !"overdue".equals(record.getStatus())) {
            throw new ServiceException("仅公司收款的已逾期期次可以再次提醒");
        }
        LocalDateTime now = LocalDateTime.now();
        updateRecord(record, "overdue", dto, update -> update
            .set(CarOrderRepaymentRecord::getReminderCount, safeCount(record.getReminderCount()) + 1)
            .set(CarOrderRepaymentRecord::getLastReminderTime, now)
            .set(CarOrderRepaymentRecord::getRemark, "再次提醒：" + dto.getReason().trim()));
        recordManualAction(recordId, dto, ACTION_REMIND_AGAIN, "overdue", now);
        appendNotification(record, financeCase, dto.getRequestId(), REMIND_PERMISSION,
            OVERDUE_SCENE_CODE, EVENT_NOTIFICATION, "repayment-overdue");
        return requireVisibleRecord(recordId, REMIND_PERMISSION);
    }

    /**
     * 到期前提醒只记录金融人员明确提交的通知事实，不改变期次状态。即使距离应还日较远也允许提醒，
     * 由金融人员结合客户约定自行判断时机；同一期次可使用不同请求标识多次提交。
     */
    @Transactional(rollbackFor = Exception.class)
    public RepaymentReminderVO remindBeforeDue(Long recordId, RepaymentReminderActionDTO dto) {
        LockedRepayment locked = requireLockedRepayment(recordId, REMIND_PERMISSION);
        CarOrderRepaymentRecord record = locked.record();
        CarFinanceCase financeCase = locked.financeCase();
        if (isRepeatedAction(recordId, dto.getRequestId(), ACTION_REMIND_BEFORE_DUE)) {
            return requireVisibleRecord(recordId, REMIND_PERMISSION);
        }
        assertVersion(record, dto.getVersion());
        assertCompanyActiveRepayment(financeCase);
        if (!"unpaid".equals(record.getStatus())) {
            throw new ServiceException("仅待还期次可以发送到期提醒");
        }
        if (record.getDueDate() == null || record.getDueDate().isBefore(LocalDate.now())) {
            throw new ServiceException("应还日已过的期次请先人工标记逾期");
        }
        LocalDateTime now = LocalDateTime.now();
        updateRecord(record, "unpaid", dto, update -> update
            .set(CarOrderRepaymentRecord::getReminderCount, safeCount(record.getReminderCount()) + 1)
            .set(CarOrderRepaymentRecord::getLastReminderTime, now)
            .set(CarOrderRepaymentRecord::getRemark, "到期提醒：" + dto.getReason().trim()));
        recordManualAction(recordId, dto, ACTION_REMIND_BEFORE_DUE, "unpaid", now);
        appendNotification(record, financeCase, dto.getRequestId(), REMIND_PERMISSION,
            DUE_SCENE_CODE, EVENT_DUE_NOTIFICATION, "repayment-due");
        return requireVisibleRecord(recordId, REMIND_PERMISSION);
    }

    public List<RepaymentNotificationLogVO> notifications(Long recordId) {
        requireVisibleRecord(recordId, QUERY_PERMISSION);
        return reminderMapper.selectNotificationLogs(recordId);
    }

    /** Outbox 消费入口。站内消息固定生成，只有真实尝试且失败的短信才进入重试。 */
    public void dispatchNotificationFromOutbox(BusinessOutbox event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.getPayloadJson());
        long receiverUserId = payload.path("receiverUserId").asLong(0L);
        long orderId = payload.path("orderId").asLong(0L);
        String outId = payload.path("outId").asText(null);
        String sceneCode = payload.path("sceneCode").asText(OVERDUE_SCENE_CODE);
        if (receiverUserId <= 0L || orderId <= 0L || StringUtils.isEmpty(outId)
            || (!OVERDUE_SCENE_CODE.equals(sceneCode) && !DUE_SCENE_CODE.equals(sceneCode))) {
            throw new ServiceException("还款提醒通知事件缺少客户、订单、场景或业务键");
        }
        Map<String, String> params = new LinkedHashMap<>();
        JsonNode paramsNode = payload.path("templateParams");
        if (paramsNode.isObject()) {
            paramsNode.fields().forEachRemaining(entry -> params.put(entry.getKey(), entry.getValue().asText("")));
        }
        DistMessageNotifyDispatchVO result = messageNotifyService.dispatchMandatoryInAppAndOptionalSmsFromOutbox(
            sceneCode, receiverUserId, outId, "REPAYMENT_ORDER", orderId, null, "owner", params);
        if (agentNotificationService != null) {
            agentNotificationService.dispatchForOrderFromOutbox(sceneCode, orderId, outId, params, "ORDER");
        }
        if (Boolean.TRUE.equals(result.getSmsAttempted()) && !Boolean.TRUE.equals(result.getSmsSuccess())) {
            throw new ServiceException("还款提醒短信发送失败：" + result.getSmsMessage());
        }
    }

    private void appendNotification(CarOrderRepaymentRecord record, CarFinanceCase financeCase,
                                    String requestId, String permission, String sceneCode,
                                    String eventType, String outIdPrefix) {
        RepaymentReminderVO detail = requireVisibleRecord(record.getId(), permission);
        String outId = outIdPrefix + ":" + record.getId() + ":" + requestId;
        Map<String, String> templateParams = new LinkedHashMap<>();
        templateParams.put("vehicleName", vehicleName(detail));
        templateParams.put("periodNo", String.valueOf(record.getPeriodNo()));
        templateParams.put("dueDate", String.valueOf(record.getDueDate()));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("receiverUserId", detail.getCustomerUserId());
        payload.put("orderId", record.getOrderId());
        payload.put("financeCaseId", financeCase.getId());
        payload.put("repaymentRecordId", record.getId());
        payload.put("sceneCode", sceneCode);
        payload.put("outId", outId);
        payload.put("templateParams", templateParams);
        outboxService.append("repayment_record", record.getId(), eventType, outId, payload);
    }

    private String vehicleName(RepaymentReminderVO detail) {
        String model = StringUtils.isEmpty(detail.getModelName()) ? "贷款车辆" : detail.getModelName();
        return StringUtils.isEmpty(detail.getVariantName()) ? model : model + " " + detail.getVariantName();
    }

    private void updateRecord(CarOrderRepaymentRecord record, String expectedStatus, RepaymentReminderActionDTO dto,
                              java.util.function.UnaryOperator<LambdaUpdateWrapper<CarOrderRepaymentRecord>> customizer) {
        LambdaUpdateWrapper<CarOrderRepaymentRecord> update = new LambdaUpdateWrapper<CarOrderRepaymentRecord>()
            .eq(CarOrderRepaymentRecord::getId, record.getId())
            .eq(CarOrderRepaymentRecord::getStatus, expectedStatus)
            .eq(CarOrderRepaymentRecord::getVersion, record.getVersion())
            .set(CarOrderRepaymentRecord::getLastActionRequestId, dto.getRequestId().trim())
            .set(CarOrderRepaymentRecord::getVersion, record.getVersion() + 1)
            .set(CarOrderRepaymentRecord::getUpdateBy, SecurityUtils.getUsername());
        if (repaymentRecordMapper.update(null, customizer.apply(update)) != 1) {
            throw new ServiceException("还款期次已被其他人员修改，请刷新后重试");
        }
    }

    private CarFinanceCase requireLockedCase(Long financeCaseId, String permission) {
        if (financeCaseId == null || financeCaseMapper.lockById(financeCaseId) == null) {
            throw new ServiceException("金融档案不存在");
        }
        CarFinanceCase financeCase = financeCaseMapper.selectById(financeCaseId);
        if (financeCase == null) {
            throw new ServiceException("金融档案不存在");
        }
        assertAccessible(financeCase, permission);
        return financeCase;
    }

    /**
     * 人工期次操作先锁期次、再锁金融档案，与到账登记的写入顺序保持一致。收款方修改会锁金融档案，
     * 因此若它先执行，期次操作会在拿到锁后读取最新收款方并拒绝银行逾期；若期次操作先执行，
     * 收款方修改会在其提交后看到显式逾期并拒绝切换，不会写出矛盾状态。
     */
    private LockedRepayment requireLockedRepayment(Long recordId, String permission) {
        CarOrderRepaymentRecord record = repaymentRecordMapper.selectByIdForUpdate(recordId);
        if (record == null) {
            throw new ServiceException("还款期次不存在");
        }
        Long financeCaseId = financeCaseMapper.lockByOrderId(record.getOrderId());
        if (financeCaseId == null) {
            throw new ServiceException("金融档案不存在");
        }
        CarFinanceCase financeCase = financeCaseMapper.selectById(financeCaseId);
        if (financeCase == null) {
            throw new ServiceException("金融档案不存在");
        }
        assertAccessible(financeCase, permission);
        if (record.getVersion() == null) {
            record.setVersion(0);
        }
        return new LockedRepayment(record, financeCase);
    }

    private void assertAccessible(CarFinanceCase financeCase, String permission) {
        if (!scopePolicy.canAccessCurrentHandler(financeCase.getHandlerSysUserId(), permission)) {
            throw new ServiceException("无权操作该金融档案");
        }
    }

    /** 公司收款且贷款仍在还款中，才具备发送到期或逾期提醒的业务前提。 */
    private void assertCompanyActiveRepayment(CarFinanceCase financeCase) {
        if (!RECIPIENT_COMPANY.equals(financeCase.getRepaymentRecipientType())) {
            throw new ServiceException("银行还款由客户与银行核对，后台不能发送还款提醒");
        }
        if (!ACTIVE_FINANCE_STATUSES.contains(financeCase.getStatus())) {
            throw new ServiceException("贷款未处于还款中或已经结清");
        }
    }

    private RepaymentReminderVO requireVisibleRecord(Long recordId, String permission) {
        ScopeArguments scope = currentScope(permission);
        RepaymentReminderVO detail = reminderMapper.selectByRecordId(recordId,
            scope.type(), scope.userId(), scope.handlerIds());
        if (detail == null) {
            throw new ServiceException("还款期次不存在或无权访问");
        }
        return detail;
    }

    private ScopeArguments currentScope(String permission) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent(permission);
        List<Long> handlerIds = scopePolicy.resolveCurrentHandlerIds(permission);
        return new ScopeArguments(scope.type().name(), scope.userId(), handlerIds);
    }

    private boolean isRepeatedAction(Long recordId, String requestId, String actionType) {
        String existingActionType = reminderMapper.selectManualActionType(recordId, requestId.trim());
        if (existingActionType == null) {
            return false;
        }
        if (!actionType.equals(existingActionType)) {
            throw new ServiceException("该请求标识已用于其他还款操作，请重新提交");
        }
        return true;
    }

    private void recordManualAction(Long recordId, RepaymentReminderActionDTO dto, String actionType,
                                    String resultStatus, LocalDateTime createTime) {
        if (reminderMapper.insertManualAction(recordId, dto.getRequestId().trim(), actionType,
            dto.getReason().trim(), SecurityUtils.getUserId(), resultStatus, createTime) != 1) {
            throw new ServiceException("还款人工操作记录写入失败");
        }
    }

    private void assertVersion(CarOrderRepaymentRecord record, Integer expectedVersion) {
        if (expectedVersion == null || !expectedVersion.equals(record.getVersion())) {
            throw new ServiceException("还款期次版本已变化，请刷新后重试");
        }
    }

    private int safeCount(Integer value) {
        return value == null ? 0 : value;
    }

    private record LockedRepayment(CarOrderRepaymentRecord record, CarFinanceCase financeCase) { }

    private record ScopeArguments(String type, Long userId, List<Long> handlerIds) { }
}
