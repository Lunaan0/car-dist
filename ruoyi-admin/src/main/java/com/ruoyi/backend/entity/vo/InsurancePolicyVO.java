package com.ruoyi.backend.entity.vo;
import com.ruoyi.backend.entity.domain.*;
import lombok.Data;
import java.time.LocalDate;
import java.util.List;
/** 保单台账展示对象，客户和车辆字段来自订单，不重复沉淀。 */
@Data public class InsurancePolicyVO {
    private Long id, orderId, productId, premiumCents, commissionCents; private String orderNo, customerName, variantName, policyNo, insurerName, productName, insuranceType, status, remark;
    private LocalDate effectiveDate, expiryDate;
    private List<CarInsuranceMaterial> materials; private List<CarInsuranceRenewalFollowup> followups; private List<CarInsuranceClaim> claims;
}
