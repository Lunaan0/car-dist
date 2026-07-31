package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 技师确认服务完成时提交的可选完工资料。 */
@Data
public class TechnicianOrderCompleteDTO {

    /** 完工现场图片的对象键，最多三张；为空时仍允许完成服务。 */
    @Size(max = 3, message = "完工图片最多上传 3 张")
    private List<String> completionImages;

    /** 技师补充的完工说明；未填写时按空值处理。 */
    @Size(max = 500, message = "完工备注不能超过 500 个字符")
    private String completionRemark;
}
