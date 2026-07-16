package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 车型版本可选销售套餐。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_sale_package")
public class CarSalePackage extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long variantId;
    private String packageName;
    private String description;
    /** JSON 字符串数组，订单创建时按原值快照。 */
    private String packageContent;
    /** 单位分，正数增加售价，负数代表套餐优惠。 */
    private Long priceAdjustmentCents;
    private Boolean isActive;
    private Integer sortOrder;
}
