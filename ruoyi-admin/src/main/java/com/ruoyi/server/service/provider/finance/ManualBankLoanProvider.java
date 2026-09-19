package com.ruoyi.server.service.provider.finance;

import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarFinanceMaterial;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 默认人工银行通道：不向外部发送敏感资料，只登记一个稳定的人工申请号。
 * 真实银行 Provider 使用更高优先级并声明其支持的机构即可替换。
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class ManualBankLoanProvider implements BankLoanProvider {

    @Override
    public String providerCode() {
        return "manual";
    }

    @Override
    public boolean supports(String institutionName) {
        return true;
    }

    @Override
    public SubmissionResult submit(String idempotencyKey, CarFinanceCase financeCase,
                                   List<CarFinanceMaterial> materials) {
        return new SubmissionResult(
            "MANUAL-" + financeCase.getId(),
            "waiting_manual_bank_review"
        );
    }

    @Override
    public boolean allowsManualApproval() {
        return true;
    }
}
