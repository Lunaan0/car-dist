package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * App 客户端头像更新请求。
 *
 * <p>头像文件需先通过 App 对象存储上传接口上传到公开头像目录，再将服务端返回的稳定访问地址提交到本接口。
 * 不接收用户 ID，用户归属始终由登录令牌解析，防止客户端篡改其他账号的头像。</p>
 */
@Data
@Schema(description = "App 当前登录用户头像更新请求")
public class AppUserAvatarUpdateDTO {

    @NotBlank(message = "头像对象键不能为空")
    @Size(max = 500, message = "头像对象键长度不能超过500个字符")
    @Schema(description = "对象存储上传成功后返回的 objectKey，不保存 accessUrl",
        example = "avatar/2026/07/25/example.jpg")
    private String objectKey;
}
