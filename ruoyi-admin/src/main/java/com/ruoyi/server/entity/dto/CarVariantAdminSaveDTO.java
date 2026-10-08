package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CarVariantAdminSaveDTO {

    private Long id;

    @NotNull(message = "所属车型不能为空")
    private Long modelId;

    @NotBlank(message = "版本名称不能为空")
    @Size(max = 64, message = "版本名称不能超过64个字符")
    private String name;

    /** 可选的版本专属展示图片对象键。 */
    @Size(max = 500, message = "版本展示图片路径不能超过500个字符")
    private String imagePath;

    @Size(max = 500, message = "版本展示原图路径不能超过500个字符")
    private String originalImagePath;

    @NotNull(message = "官方售价不能为空")
    @PositiveOrZero(message = "官方售价不能小于0")
    private Long priceCents;

    @Min(value = 0, message = "整车成本不能小于0")
    private Long vehicleCostCents;
    @Min(value = 0, message = "上牌成本不能小于0")
    private Long licenseCostCents;
    @Min(value = 0, message = "GPS成本不能小于0")
    private Long gpsCostCents;
    @Min(value = 0, message = "客户服务成本不能小于0")
    private Long customerServiceCostCents;
    @Min(value = 0, message = "保险成本不能小于0")
    private Long insuranceCostCents;

    @NotNull(message = "续航里程不能为空")
    @Min(value = 0, message = "续航里程不能小于0")
    @Max(value = 32767, message = "续航里程不能超过32767公里")
    private Integer rangeKm;

    @NotNull(message = "驱动形式不能为空")
    private Integer driveType;

    @NotNull(message = "能源类型不能为空")
    private Integer energyType;

    @NotNull(message = "座位数不能为空")
    @Min(value = 1, message = "座位数不能小于1")
    @Max(value = 127, message = "座位数不能超过127")
    private Integer seats;

    private String features;

    @Size(max = 2000, message = "整车参数不能超过2000个字符")
    private String specificationsJson;

    private Boolean isDefault;

    @NotNull(message = "质保年限不能为空")
    @Min(value = 0, message = "质保年限不能小于0")
    @Max(value = 20, message = "质保年限不能超过20年")
    private Integer warrantyYears;

    @Size(max = 1000, message = "质保范围不能超过1000个字符")
    private String warrantyScope;

    @Size(max = 255, message = "版本备注不能超过255个字符")
    private String remark;
}
