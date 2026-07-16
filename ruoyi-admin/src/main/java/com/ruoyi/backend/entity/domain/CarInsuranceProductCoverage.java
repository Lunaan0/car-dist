package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 保险产品与保障项目的配置关系。
 *
 * <p>保额和免赔额属于产品配置，不写入通用保障项目主数据。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_product_coverage")
public class CarInsuranceProductCoverage extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long productId;

    private Long coverageItemId;

    /** 该保险产品中本保障项目的保费，单位为分。 */
    private Long premiumCents;

    /** 是否在“基本险”套餐中默认勾选。 */
    private Boolean basicDefault;

    private Long coverageAmountCents;

    private String deductibleDescription;

    private Integer sortOrder;
}
