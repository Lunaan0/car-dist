package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 已成交或录入中的保单台账，方案名称保留快照以保证历史数据可追溯。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_policy")
public class CarInsurancePolicy extends BaseEntity {
    /** 保单台账主键。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 关联订单主键；保单建档后不可变更。 */
    private Long orderId;

    /** 保险业务类型：initial 为购车初保，renewal 为续保。 */
    private String policyKind;

    /** 续保来源保单；初保为空。 */
    private Long renewalOfPolicyId;

    /** 防止同一购车订单重复生成初保，并允许后续续保独立建单。 */
    private String businessKey;

    /** 关联保险产品主键；允许为空以支持手工录入的非目录产品。 */
    private Long productId;

    /** 系统生成的保单业务号；创建后不可由客户端修改。 */
    private String policyNo;

    /** 承保保险公司名称。 */
    private String insurerName;

    /** 产品或方案名称快照，避免目录变更影响历史保单。 */
    private String productName;

    /** 险种类型。 */
    private String insuranceType;

    /** 保单状态，取值为草稿、有效、已到期或已取消等流程状态。 */
    private String status;

    /** 已选保险项及新车计算器参数、保费明细的原始快照。 */
    private String coverageSnapshotJson;

    /** 已上传保单资料的 JSON 列表，包含资料类型、文件名及对象存储键。 */
    private String materialJson;

    /** 保险责任生效日期。 */
    private LocalDate effectiveDate;

    /** 保险责任到期日期，用于续保提醒及到期筛选。 */
    private LocalDate expiryDate;

    /** 实收保费，单位为分；使用新车计算器时由服务端统一计算。 */
    private Long premiumCents;

    /** 该保单冻结的保险成本，单位为分。 */
    private Long costCents;

    /** 支付来源：car_final_payment（初保）或 insurance_payment（续保）。 */
    private String paymentSource;

    /** 保险实际渠道返佣（分），不得用客户保费推算。 */
    @JsonIgnore
    private Long rebateCents;

    /** 0未支付，1已支付；保单流程状态与付款状态分离，避免保单生效被误当成收款成功。 */
    private String payStatus;

    /** 支付确认时间。 */
    private LocalDateTime paidTime;

    /** 经办系统用户主键。 */
    private Long handlerSysUserId;
}
