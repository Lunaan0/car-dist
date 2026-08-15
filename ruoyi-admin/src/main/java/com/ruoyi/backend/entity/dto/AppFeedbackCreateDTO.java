package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** App 意见反馈提交参数。 */
@Data
public class AppFeedbackCreateDTO {
    @NotBlank(message = "反馈分类不能为空")
    @Size(max = 32, message = "反馈分类不能超过32个字符")
    private String category;
    @NotBlank(message = "反馈内容不能为空")
    @Size(max = 1000, message = "反馈内容不能超过1000个字符")
    private String content;
    @Size(max = 100, message = "联系方式不能超过100个字符")
    private String contact;
    @Size(max = 3, message = "反馈截图最多上传3张")
    private List<String> attachmentObjectKeys;
}
