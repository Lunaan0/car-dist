package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 门店配件库存手工调整参数。 */
@Data
@Schema(description = "门店配件库存调整参数")
public class StoreAccessoryInventoryAdjustDTO {

    @NotBlank(message = "请选择库存调整方式")
    @Schema(description = "调整方式：INBOUND入库、OUTBOUND出库、STOCKTAKE盘点", example = "INBOUND")
    private String operationType;

    @NotNull(message = "请输入库存数量")
    @Schema(description = "入库或出库时为变动数量；盘点时为实盘后的目标库存", example = "10")
    private Integer quantity;

    @Size(max = 200, message = "调整原因不能超过200个字符")
    @Schema(description = "库存调整原因，可不填写", example = "月度到货入库")
    private String reason;
}
