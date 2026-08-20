package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 门店配件库存流水原始数据。 */
@Data
@Schema(description = "门店配件库存流水数据")
public class StoreAccessoryInventoryFlowVO {

    private Long id;
    private Long storeId;
    private String storeName;
    private Long accessoryId;
    private String accessoryName;
    private String flowType;
    private Integer changeQuantity;
    private Integer beforeStock;
    private Integer afterStock;
    private String reason;
    private String operatorName;
    private Long orderId;
    private Long orderItemId;
    private LocalDateTime createTime;
}
