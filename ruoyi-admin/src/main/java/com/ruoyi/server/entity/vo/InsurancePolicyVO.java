package com.ruoyi.server.entity.vo;

import com.ruoyi.server.entity.domain.CarInsuranceEvent;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 保单台账展示对象，客户和车辆字段来自订单，不重复沉淀。 */
@Data
public class InsurancePolicyVO {

    private Long id;

    private Long orderId;

    private String policyKind;
    private Long renewalOfPolicyId;
    private String businessKey;

    private Long productId;

    private Long premiumCents;

    private Long costCents;
    private String paymentSource;

    /** 保险实际渠道返佣（分），不以保费代替。 */
    private Long rebateCents;

    /** 0 未确认收款，1 已确认收款，2 原收款已退款。 */
    private String payStatus;

    /** 收款确认时间。 */
    private LocalDateTime paidTime;

    private String orderNo;

    private String customerName;

    private String variantName;

    private String policyNo;

    private String insurerName;

    private String productName;

    private String insuranceType;

    private String status;

    /** 新车计算器选择和保费明细的原始 JSON 快照。 */
    private String coverageSnapshotJson;

    private String remark;

    private LocalDate effectiveDate;

    private LocalDate expiryDate;

    private List<InsuranceMaterialVO> materials;

    /** 来自真实 car_insurance_event 表的续保、理赔等保单动态。 */
    private List<CarInsuranceEvent> events;
}
