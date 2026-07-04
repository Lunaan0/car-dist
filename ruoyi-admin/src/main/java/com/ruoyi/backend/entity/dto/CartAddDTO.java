package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "购物车加购请求")
public class CartAddDTO {

    @NotNull(message = "商品ID不能为空")
    @Schema(description = "商品 ID", example = "1001", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long productId;

    @Min(value = 1, message = "数量最少为1")
    @Schema(description = "加购数量，默认为 1", example = "1")
    private Integer quantity = 1;
}
