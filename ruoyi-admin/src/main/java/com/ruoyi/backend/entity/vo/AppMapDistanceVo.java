package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

@Data
@Schema(description = "地图测距结果")
public class AppMapDistanceVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "高德返回的起点序号，多个起点测距时用于对应 origins 中的位置", example = "1")
    private String originId;

    @Schema(description = "高德返回的终点序号", example = "1")
    private String destinationId;

    @Schema(description = "距离，单位米；保持高德原始返回值，前端可自行决定展示单位", example = "10333")
    private String distanceMeters;

    @Schema(description = "距离，单位公里；由 distanceMeters 换算得到，便于业务直接排序或计算", example = "10.333")
    private BigDecimal distanceKilometers;

    @Schema(description = "预计耗时，单位秒；直线距离类型可能为空", example = "1500")
    private String durationSeconds;

    @Schema(description = "单条测距结果的错误说明；高德仅在该起终点测距失败时返回", example = "未知错误")
    private String info;

    @Schema(description = "单条测距结果的错误码；高德仅在该起终点测距失败时返回", example = "1")
    private String code;
}
