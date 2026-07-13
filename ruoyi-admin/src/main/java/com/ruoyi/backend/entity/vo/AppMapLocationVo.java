package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

@Data
@Schema(description = "逆地理编码地址结果")
public class AppMapLocationVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "城市电话区号", example = "010")
    private String cityCode;

    @Schema(description = "行政区划 adcode", example = "110101")
    private String adcode;

    @Schema(description = "省份名称", example = "北京市")
    private String province;

    @Schema(description = "城市名称", example = "北京市")
    private String city;

    @Schema(description = "区县名称", example = "东城区")
    private String district;

    @Schema(description = "乡镇或街道办名称", example = "中关村街道")
    private String township;

    @Schema(description = "道路名称", example = "中关村大街")
    private String street;

    @Schema(description = "门牌号", example = "27号")
    private String number;

    @Schema(description = "格式化后的完整地址", example = "北京市东城区东长安街")
    private String fullAddress;
}
