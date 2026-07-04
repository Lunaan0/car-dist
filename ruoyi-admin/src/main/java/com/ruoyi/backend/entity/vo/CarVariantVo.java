package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "车型配置版本")
public class CarVariantVo {

    @Schema(description = "配置版本 ID", example = "10")
    private Long id;

    @Schema(description = "配置名称", example = "智驾 Pro 版")
    private String name;

    @Schema(description = "官方售价，单位分", example = "18980000")
    private Long priceCents;

    @Schema(description = "续航里程，单位 km", example = "620")
    private Integer rangeKm;

    @Schema(description = "座位数", example = "5")
    private Integer seats;

    @Schema(description = "驱动类型", example = "后驱")
    private String driveType;

    @ArraySchema(schema = @Schema(description = "配置亮点", example = "L2 智驾"))
    private List<String> features;

    @Schema(description = "是否默认展示", example = "true")
    private Boolean isDefault;
}
