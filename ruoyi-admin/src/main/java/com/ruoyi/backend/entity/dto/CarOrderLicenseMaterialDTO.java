package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 上牌资料提交或审核结果。附件地址由通用上传接口产生。 */
@Data
public class CarOrderLicenseMaterialDTO {
    @NotNull(message = "上牌工单ID不能为空")
    private Long licenseId;
    private String materialUrls;
    private String materialStatus;
    private String materialRemark;
}
