package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class CarModelAdminSaveDTO {

    private Long id;

    @NotBlank(message = "车型编码不能为空")
    @Size(max = 32, message = "车型编码不能超过32个字符")
    private String code;

    @NotBlank(message = "车型名称不能为空")
    @Size(max = 64, message = "车型名称不能超过64个字符")
    private String name;

    @Size(max = 255, message = "封面图路径不能超过255个字符")
    private String imagePath;

    @Size(max = 500, message = "封面原图路径不能超过500个字符")
    private String originalImagePath;

    /** 详情图对象键列表，按上传顺序轮播展示；最多5张，保存时拼接为逗号分隔字符串。 */
    @Size(max = 5, message = "详情图最多5张")
    private List<@Size(max = 500, message = "详情图路径不能超过500个字符") String> detailImages;

    @NotBlank(message = "品牌不能为空")
    @Size(max = 32, message = "品牌不能超过32个字符")
    private String brand;

    @NotBlank(message = "车型类别不能为空")
    @Size(max = 30, message = "车型类别不能超过30个字符")
    private String category;

    private String description;

    @NotNull(message = "车源状态不能为空")
    private Integer status;

    private Boolean isActive;

    @Min(value = 0, message = "排序不能小于0")
    @Max(value = 32767, message = "排序不能超过32767")
    private Integer sortOrder;

    @Size(max = 255, message = "运营备注不能超过255个字符")
    private String remark;
}
