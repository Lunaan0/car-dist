package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** App 端新增或补充一项技师技能时提交的原始数据。 */
@Data
public class ServiceTechnicianSkillApplyDTO {

    @NotBlank(message = "技能编码不能为空")
    private String skillCode;

    @NotBlank(message = "每项技能均需上传证明材料")
    private String certificateUrls;
}
