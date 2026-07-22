package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 业务员记录客户售后跟进时提交的原始内容。 */
@Data
public class SalesmanAfterSaleFollowRecordCreateDTO {

    /** 电话、短信、微信、到店等原始沟通方式编码，由前端维护展示文案。 */
    @Size(max = 32, message = "跟进方式长度不能超过32个字符")
    private String followMethod;

    /** 不加工为模板文案，按业务员实际录入内容保存。 */
    @NotBlank(message = "跟进内容不能为空")
    @Size(max = 1000, message = "跟进内容长度不能超过1000个字符")
    private String eventContent;
}
