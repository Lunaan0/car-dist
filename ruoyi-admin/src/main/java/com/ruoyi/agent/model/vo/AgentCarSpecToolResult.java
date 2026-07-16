package com.ruoyi.agent.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * Agent 车型参数工具返回结果。
 */
@Data
@Schema(description = "Agent 车型参数工具结果")
public class AgentCarSpecToolResult {

    @Schema(description = "是否查询成功")
    private Boolean success;

    @Schema(description = "是否需要继续补充信息")
    private Boolean needClarification;

    @Schema(description = "结果说明")
    private String message;

    @Schema(description = "车型 ID")
    private Long carModelId;

    @Schema(description = "车型名称")
    private String carModelName;

    @Schema(description = "品牌名称")
    private String brand;

    @Schema(description = "版本 ID")
    private Long variantId;

    @Schema(description = "版本名称")
    private String variantName;

    @Schema(description = "车型状态文案")
    private String statusText;

    @Schema(description = "版本指导价，单位分")
    private Long variantPriceCents;

    @Schema(description = "续航里程，单位 km")
    private Integer rangeKm;

    @Schema(description = "座位数")
    private Integer seats;

    @Schema(description = "驱动形式")
    private String driveType;

    @Schema(description = "车型简介")
    private String description;

    @Schema(description = "版本亮点")
    private List<String> features;

    @Schema(description = "当前车型下可选版本名称列表")
    private List<String> availableVariantNames;
}
