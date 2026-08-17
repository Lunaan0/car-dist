package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 车型版本对应的厂家保养里程规则。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_maintenance_rule")
public class CarMaintenanceRule extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long variantId;
    private Integer firstMaintenanceMileageKm;
    private Integer regularIntervalKm;
    private Integer ruleVersion;
    private Boolean enabled;
}
