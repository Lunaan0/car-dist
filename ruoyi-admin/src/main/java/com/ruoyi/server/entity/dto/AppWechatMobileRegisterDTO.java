package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

/** 移动 App 微信身份已完成手机号验证后的实名车主注册请求。 */
@Data
@Schema(description = "移动 App 微信车主实名注册请求；姓名和证件号通过 HTTPS 传输，响应只返回脱敏资料")
public class AppWechatMobileRegisterDTO {
    @NotBlank(message = "注册凭证不能为空")
    private String registrationToken;

    @Schema(description = "登录密码，6-20 位；仅内地身份证必填，港澳台证件微信登录可不设置", example = "abc12345")
    private String password;

    @NotBlank(message = "真实姓名不能为空")
    @Schema(description = "真实姓名，服务端校验后保存", example = "张三", requiredMode = Schema.RequiredMode.REQUIRED)
    private String realName;

    @NotBlank(message = "证件号不能为空")
    @Schema(description = "证件号；内地为 18 位居民身份证，其他类型按证件格式校验", example = "110105194912310038", requiredMode = Schema.RequiredMode.REQUIRED)
    private String idCardNo;

    @Schema(description = "证件类型：MAINLAND_ID/HK_MO_PERMIT/TW_PERMIT/RESIDENCE_PERMIT；空默认内地身份证。非内地走人工审核，需上传证件照", example = "MAINLAND_ID")
    private String idCardType;

    @Schema(description = "证件照片 objectKey 列表（正反面，1-2 张）；仅港澳台证件必填")
    private List<String> idCardImages;

    @Schema(description = "推荐人推荐码，可选；服务端会校验推荐码并建立推荐关系", example = "LCABC123")
    private String promotionCode;

    @Schema(description = "历史兼容字段，不再作为实名资料；新客户端不要传")
    private String username;
}
