package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "购物车全选状态请求")
public class CartSelectAllDTO {

    @NotNull(message = "选中状态不能为空")
    @Schema(description = "是否选中全部购物车商品", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean selected;
}
