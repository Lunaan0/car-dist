package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Schema(description = "车型配置版本")
public class CarVariantVo {

    @Schema(description = "配置版本 ID", example = "10")
    private Long id;

    @Schema(description = "配置名称", example = "智驾 Pro 版")
    private String name;

    @Schema(description = "版本专属展示图片对象键；为空时使用车型封面图")
    private String imagePath;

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

    /**
     * 版本整车参数。标准参数的值为统一单位数值；自定义参数的值为包含 value/unit 的对象。
     */
    private Map<String, Object> specifications;

    @Schema(description = "是否默认展示", example = "true")
    private Boolean isDefault;

    @Schema(description = "整车质保年限，0表示当前版本不提供整车质保", example = "3")
    private Integer warrantyYears;

    @Schema(description = "整车质保范围", example = "三电系统、驱动总成及整车核心部件")
    private String warrantyScope;

    /** 当前版本可选且已上架的销售套餐。 */
    private List<CarSalePackageVo> packageList;
}
