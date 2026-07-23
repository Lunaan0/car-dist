package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceSettlement;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.dto.FinanceAuditDTO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceSettlementMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistAccessoryOrderService;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import com.ruoyi.backend.service.DistReferralIncomeDetailService;
import com.ruoyi.backend.service.IDistReportCenterService;
import com.ruoyi.backend.service.IDistRescueOrderService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistFinanceCenterServiceImplTest {

    @Mock private DistFinanceLedgerMapper ledgerMapper;
    @Mock private DistFinanceSettlementMapper settlementMapper;
    @Mock private DistFinanceWithdrawalMapper withdrawalMapper;
    @Mock private DistReferralIncomeDetailService referralIncomeService;
    @Mock private ICarOrderService carOrderService;
    @Mock private IDistUserService distUserService;
    @Mock private IDistEquityGrantService equityGrantService;
    @Mock private IDeliveryRuleConfigService deliveryRuleConfigService;
    @Mock private IDistReportCenterService reportCenterService;
    @Mock private IDistAccessoryOrderService accessoryOrderService;
    @Mock private IDistChargingOrderService chargingOrderService;
    @Mock private IDistMaintenanceOrderService maintenanceOrderService;
    @Mock private IDistRescueOrderService rescueOrderService;

    @InjectMocks
    private DistFinanceCenterServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "settlement-test"),
            DistFinanceSettlement.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "withdrawal-test"),
            DistFinanceWithdrawal.class);
    }

    @BeforeEach
    void setUpSecurityContext() {
        SysUser user = new SysUser();
        user.setUserName("finance-auditor");
        LoginUser loginUser = new LoginUser();
        loginUser.setUser(user);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(loginUser, null)
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectSettlementAuditWhenStateChangedConcurrently() {
        DistFinanceSettlement settlement = new DistFinanceSettlement();
        settlement.setId(1L);
        settlement.setSettlementStatus("draft");
        when(settlementMapper.selectById(1L)).thenReturn(settlement);
        when(settlementMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        FinanceAuditDTO dto = new FinanceAuditDTO();
        dto.setAction("confirm");

        assertThrows(ServiceException.class, () -> service.auditSettlement(1L, dto));
    }

    @Test
    void shouldNotReleaseWithdrawalLedgersWhenStateChangedConcurrently() {
        DistFinanceWithdrawal withdrawal = new DistFinanceWithdrawal();
        withdrawal.setId(2L);
        withdrawal.setAuditStatus("pending");
        when(withdrawalMapper.selectById(2L)).thenReturn(withdrawal);
        when(withdrawalMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        FinanceAuditDTO dto = new FinanceAuditDTO();
        dto.setAction("reject");

        assertThrows(ServiceException.class, () -> service.auditWithdrawal(2L, dto));
        verify(ledgerMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
    }
}
