package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 按订单唯一的车主贷款申请表，订单摘要与申请金额在首次保存时冻结。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_finance_application")
public class CarFinanceApplication extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private String orderNoSnapshot;
    private String variantNameSnapshot;
    private Long carPriceCentsSnapshot;
    private Long applicationAmountCents;
    private String applicantName;
    private String applicantPhone;
    private String applicantIdCardNo;
    private String employerName;
    private String jobTitle;
    private String employerAddress;
    private String employerPhone;
    private String residentialAddress;
    private String maritalStatus;
    private String spouseName;
    private String spousePhone;
    private String emergencyContactName;
    private String emergencyContactRelation;
    private String emergencyContactPhone;
    private String otherInfo;
}
