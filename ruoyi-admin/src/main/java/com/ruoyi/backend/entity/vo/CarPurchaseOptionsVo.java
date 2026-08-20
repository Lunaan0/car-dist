package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "App 购车配置的全国库存与提车门店选项")
public class CarPurchaseOptionsVo {

    @Schema(description = "实际查询的车型配置版本 ID", example = "1")
    private Long variantId;

    @Schema(description = "该配置在全国库存池中的可售实车数量", example = "12")
    private Long globalAvailableCount = 0L;

    @Schema(description = "全国库存池中有现车的颜色原始值")
    private List<String> availableColors = new ArrayList<>();

    @Schema(description = "全部状态正常的可选提车门店")
    private List<CarPickupStoreVo> stores = new ArrayList<>();
}
