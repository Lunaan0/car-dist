package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "购物车商品数量修改请求")
public class CartUpdateDTO {

    @NotNull(message = "商品ID不能为空")
    @Schema(description = "商品 ID", example = "1001", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long productId;

    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "数量最少为1")
    @Schema(description = "修改后的商品数量", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer quantity;
}
