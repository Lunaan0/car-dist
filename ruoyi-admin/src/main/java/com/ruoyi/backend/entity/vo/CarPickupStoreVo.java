package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "App 购车可选提车门店")
public class CarPickupStoreVo {

    @Schema(description = "门店 ID", example = "1")
    private Long storeId;

    @Schema(description = "门店名称", example = "星润汽车南昌旗舰店")
    private String storeName;

    @Schema(description = "门店地址")
    private String location;
}
