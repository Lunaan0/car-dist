package com.ruoyi.server.service.provider.finance;

import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarFinanceMaterial;

import java.util.List;

/**
 * 银行贷款通道扩展点。金融状态机只依赖本接口，后续银行 API、聚合金融平台或沙箱实现
 * 均可按机构名称路由接入，不需要修改 Controller 和订单主流程。
 */
public interface BankLoanProvider {

    String providerCode();

    boolean supports(String institutionName);

    /**
     * 提交银行申请。实现必须把 idempotencyKey 传给外部渠道并保证同一键不会重复建单。
     */
    SubmissionResult submit(String idempotencyKey, CarFinanceCase financeCase,
                            List<CarFinanceMaterial> materials);

    /**
     * 判断渠道返回的状态是否已经形成明确的贷款审批通过结论。真实银行渠道应按自身状态码覆盖该方法，
     * 不能仅凭后台人员选择“审批通过”绕过银行结果。
     */
    default boolean isApprovalGranted(String providerStatus) {
        return "approved".equalsIgnoreCase(providerStatus);
    }

    /** 人工渠道没有可自动核验的银行状态，允许主管在填写审批依据后人工形成结论。 */
    default boolean allowsManualApproval() {
        return false;
    }

    record SubmissionResult(String externalApplicationNo, String providerStatus) {
    }
}
