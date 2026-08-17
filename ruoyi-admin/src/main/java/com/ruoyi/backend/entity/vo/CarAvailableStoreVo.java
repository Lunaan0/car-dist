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

    @Schema(description = "兼容字段：该配置全国可售实车数量，不代表当前门店本地库存", example = "2")
    private Integer availableCount;

    @Schema(description = "兼容字段：全国可售颜色，多个颜色用顿号分隔")
    private String vehicleColors;

    /**
     * 旧客户端兼容字段。全国库存选店后不能在选店阶段暴露或绑定具体 VIN，服务端固定返回空值。
     */
    @Deprecated
    @Schema(description = "废弃字段，固定为空；具体 VIN 在后续配车时确定", deprecated = true)
    private String colorVinMap;
}
