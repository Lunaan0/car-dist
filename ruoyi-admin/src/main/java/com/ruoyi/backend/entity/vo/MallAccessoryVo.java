package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "商城配件商品")
public class MallAccessoryVo {

    @Schema(description = "商品 ID", example = "1001")
    private Long id;

    @Schema(description = "分类编码", example = "1")
    private Integer categoryType;

    @Schema(description = "分类名称", example = "充电配件")
    private String categoryTypeName;

    @Schema(description = "配件名称", example = "原厂充电线")
    private String accessoryName;

    @Schema(description = "配件图片地址")
    private String accessoryImage;

    @Schema(description = "适用车型", example = "全系车型")
    private String applicableModel;

    @Schema(description = "规格说明", example = "7kW 家用便携充电枪，5 米线长")
    private String specification;

    @Schema(description = "质保说明", example = "官方质保 12 个月")
    private String warrantyDesc;

    @Schema(description = "销售价格", example = "199.00")
    private BigDecimal price;

    @Schema(description = "市场价格", example = "259.00")
    private BigDecimal marketPrice;

    @Schema(description = "库存数量", example = "100")
    private Integer stock;

    @Schema(description = "单位", example = "件")
    private String unit;

    @Schema(description = "标签，多个标签按业务约定分隔", example = "热销,官方")
    private String tags;
}
