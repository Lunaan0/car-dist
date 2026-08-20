package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 车辆交付档案的私有资料。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_delivery_material")
public class CarOrderDeliveryMaterial extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long deliveryId;
    private String materialType;
    private String materialName;
    private String fileName;
    private String objectKey;
    private String contentType;
    private Long fileSize;
    private Integer sortOrder;
    private Boolean visibleToCustomer;
}
