package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 保单统一动态：续保跟进、出险理赔和资料归档通过类型区分。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_event")
public class CarInsuranceEvent extends BaseEntity {
    /** 保单动态记录主键。 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 所属保单主键，关联 car_insurance_policy.id。 */
    private Long policyId;

    /** 动态类型，当前包括续保跟进 renewal 和理赔 claim。 */
    private String eventType;

    /** 动态发生日期；未传入时由服务端默认填写当前日期。 */
    private LocalDate eventDate;

    /** 当前动态的处理状态，例如跟进状态或理赔处理状态。 */
    private String eventStatus;

    /** 动态内容，例如续保跟进记录或事故、理赔说明。 */
    private String eventContent;

    /** 扩展业务数据 JSON，例如下次跟进日期、理赔单号和理赔金额。 */
    private String extraJson;

    /** 经办系统用户主键，记录创建该动态的当前登录用户。 */
    private Long handlerSysUserId;
}
