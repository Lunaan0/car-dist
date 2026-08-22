package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistOwnerReferralProgram;
import com.ruoyi.backend.entity.dto.AppReferralRewardModeDTO;
import com.ruoyi.backend.mapper.DistFreeCarRedemptionLogMapper;
import com.ruoyi.backend.mapper.DistFreeCarRedemptionMapper;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistOwnerReferralEntitlementMapper;
import com.ruoyi.backend.mapper.DistOwnerReferralProgramMapper;
import com.ruoyi.backend.mapper.DistReferralRecordMapper;
import com.ruoyi.system.service.ISysConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OwnerReferralProgramServiceModeTest {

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
        when(loanBenefitService.hasActiveLoanForRewards(7L)).thenReturn(false);
        when(entitlementMapper.selectCount(any())).thenReturn(0L);
        when(redemptionMapper.selectCount(any())).thenReturn(0L);
        when(entitlementMapper.selectList(any())).thenReturn(List.of());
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
}
