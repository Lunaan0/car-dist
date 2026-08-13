package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.ruoyi.backend.entity.domain.DistFinanceLedger;
import com.ruoyi.backend.entity.domain.DistFinanceWithdrawal;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.entity.dto.FinanceWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.vo.SalesmanWithdrawalOverviewVO;
import com.ruoyi.backend.mapper.DistFinanceLedgerMapper;
import com.ruoyi.backend.mapper.DistFinanceWithdrawalMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesmanWithdrawalServiceTest {

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "salesman-withdrawal-test"),
            DistFinanceLedger.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "salesman-withdrawal-record-test"),
            DistFinanceWithdrawal.class);
    }

    @Test
    void shouldIncludeAvailableCommissionInWithdrawalOverview() {
        DistFinanceLedgerMapper ledgerMapper = mock(DistFinanceLedgerMapper.class);
        DistFinanceWithdrawalMapper withdrawalMapper = mock(DistFinanceWithdrawalMapper.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);
        SalesmanStoreAccessService storeAccessService = mock(SalesmanStoreAccessService.class);

        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setId(42L);
        ledger.setAmountCents(900L);
        ledger.setLedgerStatus("available");
        when(ledgerMapper.selectList(any())).thenReturn(List.of(ledger));
        when(withdrawalMapper.selectCount(any())).thenReturn(0L);
        DeliveryRuleConfigDTO config = new DeliveryRuleConfigDTO();
        config.setWithdrawThresholdCents(10_000L);
        when(ruleConfigService.getConfig()).thenReturn(config);

        SalesmanWithdrawalService service = new SalesmanWithdrawalService(
            ledgerMapper, withdrawalMapper, mock(IDistUserBankCardService.class), ruleConfigService,
            mock(IDistFinanceCenterService.class), storeAccessService);

        SalesmanWithdrawalOverviewVO overview = service.getOverview(7L);

        assertEquals(900L, overview.getAvailableAmountCents());
        ArgumentCaptor<LambdaQueryWrapper<DistFinanceLedger>> wrapperCaptor =
            ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(ledgerMapper).selectList(wrapperCaptor.capture());
        LambdaQueryWrapper<DistFinanceLedger> wrapper = wrapperCaptor.getValue();
        wrapper.getCustomSqlSegment();
        assertEquals(true, wrapper.getParamNameValuePairs().containsValue("available"));
        assertEquals(false, wrapper.getParamNameValuePairs().containsValue("settled"));
    }

    @Test
    void shouldRejectWithdrawalBelowConfiguredThreshold() {
        DistFinanceLedgerMapper ledgerMapper = mock(DistFinanceLedgerMapper.class);
        DistFinanceWithdrawalMapper withdrawalMapper = mock(DistFinanceWithdrawalMapper.class);
        IDistUserBankCardService bankCardService = mock(IDistUserBankCardService.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);

        DistFinanceLedger ledger = new DistFinanceLedger();
        ledger.setId(42L);
        ledger.setAmountCents(9_900L);
        when(ledgerMapper.selectList(any())).thenReturn(List.of(ledger));
        when(withdrawalMapper.selectCount(any())).thenReturn(0L);
        when(bankCardService.getCurrentBankCardEntity(7L)).thenReturn(new DistUserBankCard());
        DeliveryRuleConfigDTO config = new DeliveryRuleConfigDTO();
        config.setWithdrawThresholdCents(10_000L);
        when(ruleConfigService.getConfig()).thenReturn(config);

        SalesmanWithdrawalService service = new SalesmanWithdrawalService(
            ledgerMapper, withdrawalMapper, bankCardService, ruleConfigService,
            mock(IDistFinanceCenterService.class), mock(SalesmanStoreAccessService.class));
        assertThrows(com.ruoyi.common.exception.ServiceException.class,
            () -> service.createWithdrawal(7L));
    }

    @Test
    void shouldCreateWithdrawalForAllServerSideAvailableLedgers() {
        DistFinanceLedgerMapper ledgerMapper = mock(DistFinanceLedgerMapper.class);
        DistFinanceWithdrawalMapper withdrawalMapper = mock(DistFinanceWithdrawalMapper.class);
        IDistUserBankCardService bankCardService = mock(IDistUserBankCardService.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);
        IDistFinanceCenterService financeCenterService = mock(IDistFinanceCenterService.class);

        DistFinanceLedger first = new DistFinanceLedger();
        first.setId(41L);
        first.setAmountCents(1_200L);
        DistFinanceLedger second = new DistFinanceLedger();
        second.setId(42L);
        second.setAmountCents(1_567L);
        when(ledgerMapper.selectList(any())).thenReturn(List.of(first, second));
        when(withdrawalMapper.selectCount(any())).thenReturn(0L);
        when(bankCardService.getCurrentBankCardEntity(7L)).thenReturn(new DistUserBankCard());
        DeliveryRuleConfigDTO config = new DeliveryRuleConfigDTO();
        config.setWithdrawThresholdCents(1_000L);
        when(ruleConfigService.getConfig()).thenReturn(config);
        when(financeCenterService.createWithdrawal(any())).thenReturn(88L);
        DistFinanceWithdrawal created = new DistFinanceWithdrawal();
        created.setId(88L);
        created.setWithdrawalNo("TX202608080001");
        created.setApplyAmountCents(2_767L);
        created.setAuditStatus("pending");
        when(withdrawalMapper.selectById(88L)).thenReturn(created);

        SalesmanWithdrawalService service = new SalesmanWithdrawalService(
            ledgerMapper, withdrawalMapper, bankCardService, ruleConfigService,
            financeCenterService, mock(SalesmanStoreAccessService.class));

        service.createWithdrawal(7L);

        ArgumentCaptor<FinanceWithdrawalCreateDTO> dtoCaptor =
            ArgumentCaptor.forClass(FinanceWithdrawalCreateDTO.class);
        verify(financeCenterService).createWithdrawal(dtoCaptor.capture());
        assertEquals(7L, dtoCaptor.getValue().getApplicantUserId());
        assertEquals(2_767L, dtoCaptor.getValue().getApplyAmountCents());
        assertEquals(List.of(41L, 42L), dtoCaptor.getValue().getLedgerIds());
    }

    @Test
    void shouldScopeWithdrawalRecordsToCurrentSalesman() {
        DistFinanceWithdrawalMapper withdrawalMapper = mock(DistFinanceWithdrawalMapper.class);
        Page<DistFinanceWithdrawal> sourcePage = new Page<>(1, 20);
        sourcePage.setRecords(List.of());
        when(withdrawalMapper.selectPage(any(), any())).thenReturn(sourcePage);
        SalesmanWithdrawalService service = new SalesmanWithdrawalService(
            mock(DistFinanceLedgerMapper.class), withdrawalMapper, mock(IDistUserBankCardService.class),
            mock(IDeliveryRuleConfigService.class), mock(IDistFinanceCenterService.class),
            mock(SalesmanStoreAccessService.class));

        service.listWithdrawals(7L, 1, 20, "paid");

        ArgumentCaptor<LambdaQueryWrapper<DistFinanceWithdrawal>> wrapperCaptor =
            ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(withdrawalMapper).selectPage(any(), wrapperCaptor.capture());
        wrapperCaptor.getValue().getCustomSqlSegment();
        assertEquals(true, wrapperCaptor.getValue().getParamNameValuePairs().containsValue(7L));
        assertEquals(true, wrapperCaptor.getValue().getParamNameValuePairs().containsValue("paid"));
    }
}
