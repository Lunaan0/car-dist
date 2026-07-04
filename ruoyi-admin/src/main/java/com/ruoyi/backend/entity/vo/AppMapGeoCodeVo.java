package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Data
@Schema(description = "地理编码结果")
public class AppMapGeoCodeVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "经度", example = "116.397428")
    private String longitude;

    @Schema(description = "纬度", example = "39.90923")
    private String latitude;

    @Schema(description = "原始坐标串，格式为经度,纬度", example = "116.397428,39.90923")
    private String location;

    @Schema(description = "行政区划 adcode", example = "110101")
    private String adcode;

    @Schema(description = "城市电话区号", example = "010")
    private String cityCode;

    @Schema(description = "省份名称", example = "北京市")
    private String province;

    @Schema(description = "城市名称", example = "北京市")
    private String city;

    @Schema(description = "区县名称", example = "东城区")
    private String district;

    @Schema(description = "完整地址", example = "北京市东城区东长安街")
    private String fullAddress;
}
