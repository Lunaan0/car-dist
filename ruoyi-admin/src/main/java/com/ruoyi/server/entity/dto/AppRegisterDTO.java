package com.ruoyi.server.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "App 注册请求")
public class AppRegisterDTO {

    @Schema(description = "微信 openid；微信登录补充资料时必填，手机号自助注册时不需要传", example = "oUpF8uMuAJO_M2pxb1Q9zNjWeS6o")
    private String openid;

    @Schema(description = "手机号，使用短信验证码注册时必填", example = "13800138000")
    private String phone;

    @Schema(description = "手机号区号：86/852/853/886；空默认 86。非 86 区号暂不支持自助注册", example = "86")
    private String phoneRegion;

    @NotBlank(message = "密码不能为空")
    @Schema(description = "App 登录密码，注册后加密保存到 dist_user.password", example = "123456", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;

    @Schema(description = "短信验证码，未使用号码认证时必填", example = "123456")
    private String smsCode;

    @Schema(description = "阿里云号码认证 accessToken，使用号码认证注册时传入")
    private String phoneAuthAccessToken;

    @Schema(description = "用户昵称", example = "张三")
    private String username;

    @Schema(description = "头像对象键，仅支持已上传至公开 avatar 目录的 objectKey", example = "avatar/2026/07/25/example.jpg")
    private String avatar;

    @Schema(description = "注册身份；普通手机号自助注册仅支持 salesman，微信新用户补资料时为 car_owner", example = "salesman")
    private String appRole;

    @Schema(description = "注册身份兼容字段，和 appRole 同时传入时必须表示同一身份", example = "salesman")
    private String role;

    @Schema(description = "业务员申请加入的门店 ID；注册身份为 salesman 时必填", example = "1001")
    private Long storeId;

    @Schema(description = "推荐人分销用户 ID", example = "8")
    private Long referrerId;

    @Schema(description = "推荐人推广码，可选；服务端会校验推广码并解析推荐人", example = "LCABC123")
    private String promotionCode;

    @Schema(description = "业务员注册时的真实姓名；车主注册无需传入", example = "张三")
    private String realName;

    @Schema(description = "业务员注册时的18位居民身份证号；车主注册无需传入，服务端只在合同和身份校验链路内部使用", example = "110105194912310038")
    private String idCardNo;
}
