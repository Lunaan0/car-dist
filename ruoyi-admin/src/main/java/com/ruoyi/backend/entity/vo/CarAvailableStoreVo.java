package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 可售车辆门店")
public class CarAvailableStoreVo {

    @Schema(description = "门店 ID", example = "1")
    private Long storeId;

    @Schema(description = "门店名称", example = "星润汽车南昌旗舰店")
    private String storeName;

    @Schema(description = "门店地址")
    private String location;

    @Schema(description = "可售实车数量", example = "2")
    private Integer availableCount;

    @Schema(description = "可售车辆颜色，多个颜色用顿号分隔")
    private String vehicleColors;

    @Schema(description = "每个可售颜色对应的一台可用车辆 VIN，格式：颜色:VIN；多个用顿号分隔")
    private String colorVinMap;
}
