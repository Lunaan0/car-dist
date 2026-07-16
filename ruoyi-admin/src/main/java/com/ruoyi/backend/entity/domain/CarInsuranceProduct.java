package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** 保险方案目录，保障内容使用文本保存，便于对接不同保险公司的异构条款。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_insurance_product")
public class CarInsuranceProduct extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private String insurerName; private String productName; private String insuranceType;
    private String coverageContent; private String deductibleClause; private Long suggestedPremiumCents;
    private Double commissionRate; private String status;

    /** 页面回显使用，不对应产品表字段。 */
    @TableField(exist = false)
    private List<Long> coverageItemIds;

    /** 页面列表展示使用，不对应产品表字段。 */
    @TableField(exist = false)
    private List<String> coverageItemNames;

    /** 产品内项目报价配置，不对应产品表字段。 */
    @TableField(exist = false)
    private List<CarInsuranceProductCoverage> coverageItems;
}
