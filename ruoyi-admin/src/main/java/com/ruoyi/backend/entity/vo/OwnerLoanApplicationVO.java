package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarFinanceMaterial;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/** 面向车主的贷款申请，始终以关联的购车订单为作用域。 */
@Data
@Builder
public class OwnerLoanApplicationVO {
    private Long orderId;
    private String orderNo;
    private String paymentType;
    private String status;
    private CarFinanceCase financeCase;
    private List<CarFinanceMaterial> materials;
    private List<String> requiredMaterialTypes;
    private List<String> missingRequiredMaterialTypes;
    private Boolean canSubmit;
}
