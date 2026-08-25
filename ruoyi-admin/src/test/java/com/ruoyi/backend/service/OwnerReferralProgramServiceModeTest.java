package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistFreeCarRedemption;
import com.ruoyi.backend.entity.domain.DistFreeCarRedemptionLog;
import com.ruoyi.backend.entity.domain.DistOwnerReferralEntitlement;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistOwnerReferralProgram;
import com.ruoyi.backend.entity.dto.AppReferralRewardModeDTO;
import com.ruoyi.backend.entity.vo.AppFreeCarCodeVO;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.mapper.DistFreeCarRedemptionLogMapper;
import com.ruoyi.backend.mapper.DistFreeCarRedemptionMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistOwnerReferralEntitlementMapper;
import com.ruoyi.backend.mapper.DistOwnerReferralProgramMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.system.service.ISysConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnerReferralProgramServiceModeTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), "owner-referral-program-test"),
            DistFreeCarRedemption.class);
    }

    @Mock private DistOwnerReferralProgramMapper programMapper;
    @Mock private DistOwnerReferralEntitlementMapper entitlementMapper;
    @Mock private DistFreeCarRedemptionMapper redemptionMapper;
    @Mock private DistFreeCarRedemptionLogMapper redemptionLogMapper;
    @Mock private DistFinanceLedgerMapper financeLedgerMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private DistReferralRecordMapper referralRecordMapper;
    @Mock private DistReferralRecordService referralRecordService;
    @Mock private DistReferralIncomeDetailService incomeService;
    @Mock private DistUserRoleService userRoleService;
    @Mock private IDistUserService userService;
    @Mock private IDistStoreService storeService;
    @Mock private IDeliveryRuleConfigService ruleConfigService;
    @Mock private LoanReferralBenefitService loanBenefitService;
    @Mock private DistBusinessAttributionSnapshotService attributionSnapshotService;
    @Mock private OwnerReferralWithdrawalService withdrawalService;
    @Mock private FinanceComplianceService financeComplianceService;
    @Mock private ISysConfigService sysConfigService;

    private OwnerReferralProgramService service;

    @BeforeEach
    void setUp() {
        service = new OwnerReferralProgramService(
            programMapper, entitlementMapper, redemptionMapper, redemptionLogMapper,
            financeLedgerMapper, orderMapper, referralRecordMapper, referralRecordService,
            incomeService, userRoleService, userService, storeService, ruleConfigService,
            loanBenefitService, attributionSnapshotService, withdrawalService,
            financeComplianceService, sysConfigService);
        lenient().when(loanBenefitService.hasActiveLoanForRewards(7L)).thenReturn(false);
        lenient().when(entitlementMapper.selectCount(any())).thenReturn(0L);
        lenient().when(redemptionMapper.selectCount(any())).thenReturn(0L);
        lenient().when(entitlementMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void unselectedProgramOffersBothModesAndKeepsFreeCarSelection() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_UNSELECTED);
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);

        var result = service.selectMode(7L, dto(OwnerReferralProgramService.MODE_FREE_CAR, 0));

        assertEquals(OwnerReferralProgramService.MODE_FREE_CAR, program.getRewardMode());
        assertEquals(List.of(OwnerReferralProgramService.MODE_FREE_CAR,
            OwnerReferralProgramService.MODE_CASH), result.getAvailableModes());
    }

    @Test
    void reachedFreeCarTargetExposesApplyEntryForCurrentProgramOnly() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenAnswer(invocation -> {
            Wrapper<?> query = invocation.getArgument(0);
            assertTrue(query.getSqlSegment().contains("program_id"));
            return null;
        });
        when(entitlementMapper.selectCount(any())).thenReturn(10L);

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertTrue(result.getCanApply());
        assertNull(result.getStatus());
        assertFalse(result.getCanShowCode());
    }

    @Test
    void pendingRedemptionRemainsVisibleInsteadOfFallingBackToPromotion() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("pending_review"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertEquals("pending_review", result.getStatus());
        assertEquals(false, result.getCanApply());
        assertEquals(false, result.getCanShowCode());
    }

    @Test
    void approvedRedemptionExposesCodeEntry() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("approved"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertEquals(true, result.getCanShowCode());
        assertEquals(false, result.getCanApply());
        assertEquals("审核通过", result.getStatusText());

        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("code_issued"));
        result = ReflectionTestUtils.invokeMethod(service, "buildRedemptionVO", program);
        assertEquals(true, result.getCanShowCode());
        assertEquals("待门店核验", result.getStatusText());
        assertEquals(null, result.getVerifiedTime());
        assertEquals("待门店核验", ReflectionTestUtils.invokeMethod(
            service, "redemptionStatusText", "code_issued"));
        assertEquals("状态异常", ReflectionTestUtils.invokeMethod(
            service, "redemptionStatusText", "legacy_status"));
    }

    @Test
    void rejectedRedemptionCanBeSubmittedAgain() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("rejected"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertEquals(true, result.getCanApply());
        assertEquals(false, result.getCanShowCode());
    }

    @Test
    void rejectedRedemptionCannotBeReappliedAfterFreeCarWasUsed() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        program.setFreeCarUsed(1);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("rejected"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertFalse(result.getCanApply());
    }

    @Test
    void rejectedRedemptionCannotBeReappliedAfterSwitchingToCash() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_CASH);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("rejected"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertFalse(result.getCanApply());
    }

    @Test
    void verifiedRedemptionExposesVerificationTimeWithoutCode() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        DistFreeCarRedemption item = redemption("verified");
        LocalDateTime verifiedTime = LocalDateTime.of(2026, 8, 25, 11, 30);
        item.setVerifiedTime(verifiedTime);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(item);

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertEquals("已核验", result.getStatusText());
        assertEquals(verifiedTime, result.getVerifiedTime());
        assertFalse(result.getCanApply());
        assertFalse(result.getCanShowCode());
    }

    @Test
    void issueCodeDoesNotFallBackToHistoricalRedemptionWhenProgramIsMissing() {
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(null);

        assertThrows(RuntimeException.class, () -> service.issueCode(7L));
        verify(redemptionMapper, times(0)).selectOne(any(), anyBoolean());
    }

    @Test
    void approvedRedemptionReturnsDynamicCodeAndRecordsIssuedStatus() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        DistFreeCarRedemption item = redemption("approved");
        item.setId(55L);
        item.setSelectedStoreId(88L);
        item.setSelectedStoreName("测试门店");
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(item);

        AppFreeCarCodeVO result = service.issueCode(7L);

        assertNotNull(result.getCode());
        assertTrue(result.getCode().matches("\\d{6}"));
        assertEquals("code_issued", item.getRedemptionStatus());
        assertNotNull(item.getCodeHash());
        assertNotNull(item.getCodeExpireTime());
        verify(redemptionMapper).updateById(item);
        verify(redemptionLogMapper).insert(any(DistFreeCarRedemptionLog.class));
    }

    @Test
    void deliveredRedemptionCannotBeSubmittedAgain() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(redemptionMapper.selectOne(any(), anyBoolean())).thenReturn(redemption("delivered"));

        AppReferralIncomeVO.RedemptionVO result = ReflectionTestUtils.invokeMethod(
            service, "buildRedemptionVO", program);

        assertEquals("delivered", result.getStatus());
        assertEquals(false, result.getCanApply());
        assertEquals(false, result.getCanShowCode());
        assertEquals("已交车", result.getStatusText());
    }

    private DistFreeCarRedemption redemption(String status) {
        DistFreeCarRedemption redemption = new DistFreeCarRedemption();
        redemption.setProgramId(11L);
        redemption.setApplicantUserId(7L);
        redemption.setRedemptionStatus(status);
        redemption.setApplicationNo("FCR-TEST");
        return redemption;
    }

    @Test
    void cashProgramCannotSwitchBackToFreeCar() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_CASH);
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);

        assertThrows(RuntimeException.class,
            () -> service.selectMode(7L, dto(OwnerReferralProgramService.MODE_FREE_CAR, 0)));
        assertEquals(OwnerReferralProgramService.MODE_CASH, program.getRewardMode());
    }

    @Test
    void freeCarProgramCanConvertToCash() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);

        service.selectMode(7L, dto(OwnerReferralProgramService.MODE_CASH, 0));

        assertEquals(OwnerReferralProgramService.MODE_CASH, program.getRewardMode());
        assertEquals(1, program.getFreeCarAbandoned());
        assertEquals(1, program.getRevision());
    }

    @Test
    void freeCarProgramCannotConvertToCashAfterTenEffectiveDeliveries() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);
        when(entitlementMapper.selectCount(any())).thenReturn(10L);

        RuntimeException exception = assertThrows(RuntimeException.class,
            () -> service.selectMode(7L, dto(OwnerReferralProgramService.MODE_CASH, 0)));

        assertTrue(exception.getMessage().contains("已达到10台"));
        assertEquals(OwnerReferralProgramService.MODE_FREE_CAR, program.getRewardMode());
    }

    @Test
    void freeCarProgramExposesRemainingConversionProgressBeforeTarget() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);
        when(entitlementMapper.selectCount(any())).thenReturn(9L);

        var result = service.selectMode(7L, dto(OwnerReferralProgramService.MODE_FREE_CAR, 0));

        assertTrue(result.getCanConvertFreeCarToCash());
        assertEquals(9, result.getFreeCarProgress());
        assertEquals(1, result.getFreeCarRemainingCount());
        assertNull(result.getConversionRejectReason());
    }

    @Test
    void conversionSettlesDeliveredHistoryAndFreezesUndeliveredHistory() {
        DistOwnerReferralProgram program = program(OwnerReferralProgramService.MODE_FREE_CAR);
        DistOwnerReferralEntitlement delivered = entitlement(101L, 201L, "free_car_counted",
            LocalDateTime.of(2026, 8, 20, 10, 0));
        DistOwnerReferralEntitlement pending = entitlement(102L, 202L, "free_car_pending_delivery", null);
        DistReferralRecord deliveredRecord = record(101L, "REF-DELIVERED");
        DistReferralRecord pendingRecord = record(102L, "REF-PENDING");
        CarOrder deliveredOrder = order(201L, LocalDateTime.of(2026, 8, 20, 10, 0));
        CarOrder pendingOrder = order(202L, null);
        DistReferralIncomeDetail pendingDeposit = new DistReferralIncomeDetail();
        pendingDeposit.setIncomeStatus("pending");

        when(programMapper.selectOne(any(), anyBoolean())).thenReturn(program);
        when(entitlementMapper.selectList(any())).thenReturn(List.of(delivered, pending));
        when(referralRecordService.getById(101L)).thenReturn(deliveredRecord);
        when(referralRecordService.getById(102L)).thenReturn(pendingRecord);
        when(orderMapper.selectById(201L)).thenReturn(deliveredOrder);
        when(orderMapper.selectById(202L)).thenReturn(pendingOrder);
        // 已交车权益第二次创建定金流水时，模拟数据库按唯一业务号查到首段收益并跳过重复写入。
        when(incomeService.count(any())).thenReturn(0L, 1L, 0L, 0L);
        when(incomeService.getOne(any(), eq(false))).thenReturn(pendingDeposit);

        service.selectMode(7L, dto(OwnerReferralProgramService.MODE_CASH, 0));

        assertEquals(OwnerReferralProgramService.MODE_CASH, delivered.getRewardMode());
        assertEquals("cash_available", delivered.getEntitlementStatus());
        assertEquals(OwnerReferralProgramService.MODE_CASH, pending.getRewardMode());
        assertEquals("cash_pending_delivery", pending.getEntitlementStatus());
        assertEquals("settled", pendingDeposit.getIncomeStatus());
        verify(incomeService, times(3)).save(any(DistReferralIncomeDetail.class));
        verify(incomeService).updateById(pendingDeposit);
    }

    @Test
    void freeCarRecoveryRetainsSourceIncomeStoreSnapshot() {
        DistReferralIncomeDetail source = new DistReferralIncomeDetail();
        source.setId(301L);
        source.setUserId(7L);
        source.setBusinessNo("REF-FREE-CAR-301:delivery");
        source.setAmountCents(300_000L);
        source.setStoreId(10L);
        source.setSourceUserId(20L);
        when(incomeService.count(any())).thenReturn(0L);

        ReflectionTestUtils.invokeMethod(service, "createGiftRecovery", source, 201L);

        ArgumentCaptor<DistReferralIncomeDetail> recovery =
            ArgumentCaptor.forClass(DistReferralIncomeDetail.class);
        verify(incomeService).save(recovery.capture());
        assertEquals(10L, recovery.getValue().getStoreId());
        assertEquals(20L, recovery.getValue().getSourceUserId());
    }

    private DistOwnerReferralProgram program(String mode) {
        DistOwnerReferralProgram program = new DistOwnerReferralProgram();
        program.setId(11L);
        program.setUserId(7L);
        program.setQualificationOrderId(99L);
        program.setRewardMode(mode);
        program.setProgramStatus("active");
        program.setRuleVersion(OwnerReferralProgramService.RULE_VERSION);
        program.setTargetCount(10);
        program.setOrderRewardCents(200_000L);
        program.setDeliveryRewardCents(300_000L);
        program.setFreeCarPriceLimitCents(20_000_000L);
        program.setFreeCarUsed(0);
        program.setFreeCarAbandoned(0);
        program.setRevision(0);
        return program;
    }

    private AppReferralRewardModeDTO dto(String mode, int revision) {
        AppReferralRewardModeDTO dto = new AppReferralRewardModeDTO();
        dto.setMode(mode);
        dto.setExpectedRevision(revision);
        return dto;
    }

    private DistOwnerReferralEntitlement entitlement(Long recordId, Long orderId, String status,
                                                      LocalDateTime deliveredTime) {
        DistOwnerReferralEntitlement entitlement = new DistOwnerReferralEntitlement();
        entitlement.setId(orderId);
        entitlement.setProgramId(11L);
        entitlement.setBeneficiaryUserId(7L);
        entitlement.setReferralRecordId(recordId);
        entitlement.setSourceOrderId(orderId);
        entitlement.setQualificationOrderId(99L);
        entitlement.setRewardMode(OwnerReferralProgramService.MODE_FREE_CAR);
        entitlement.setEntitlementStatus(status);
        entitlement.setOrderRewardCents(200_000L);
        entitlement.setDeliveryRewardCents(300_000L);
        entitlement.setMilestoneCounted(deliveredTime == null ? 0 : 1);
        entitlement.setDepositPaidTime(LocalDateTime.of(2026, 8, 1, 10, 0));
        entitlement.setDeliveredTime(deliveredTime);
        return entitlement;
    }

    private DistReferralRecord record(Long id, String businessNo) {
        DistReferralRecord record = new DistReferralRecord();
        record.setId(id);
        record.setBusinessNo(businessNo);
        record.setReferrerStoreId(10L);
        return record;
    }

    private CarOrder order(Long id, LocalDateTime deliveredTime) {
        CarOrder order = new CarOrder();
        order.setId(id);
        order.setCustomerUserId(20L);
        order.setDeliveredTime(deliveredTime);
        return order;
    }
}
