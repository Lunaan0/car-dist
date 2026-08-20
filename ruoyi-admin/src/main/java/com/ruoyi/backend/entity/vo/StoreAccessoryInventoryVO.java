package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 门店库存页面使用的配件及本店库存原始数据。 */
@Data
@Schema(description = "门店配件库存数据")
public class StoreAccessoryInventoryVO {

    private Long accessoryId;
    private String accessoryName;
    private String accessoryImage;
    private Integer categoryType;
    private String unit;
    private String status;
    private BigDecimal price;
    private Integer stock;
    private String updateBy;
    private LocalDateTime updateTime;
}
