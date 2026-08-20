package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 门店配件库存及流水分页查询条件。 */
@Data
@Schema(description = "门店配件库存查询条件")
public class StoreAccessoryInventoryQueryDTO {

    @Min(value = 1, message = "页码不能小于1")
    @Schema(description = "页码，从1开始", example = "1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页条数不能小于1")
    @Max(value = 100, message = "每页条数不能大于100")
    @Schema(description = "每页条数，最大100", example = "20")
    private Integer pageSize = 20;

    @Schema(description = "配件名称关键字", example = "机油")
    private String accessoryName;

    @Schema(description = "配件分类编码", example = "1")
    private Integer categoryType;

    @Schema(description = "配件ID，库存流水查询时使用", example = "1001")
    private Long accessoryId;

    @Schema(description = "库存流水类型", example = "ORDER_DEDUCT")
    private String flowType;
}
