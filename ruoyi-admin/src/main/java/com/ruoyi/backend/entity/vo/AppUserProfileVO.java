package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * App 个人档案的最小展示模型。
 *
 * <p>身份证原文属于敏感信息，客户端只接收脱敏结果和由服务端计算出的展示名称，
 * 避免不同页面各自解析身份证并造成隐私口径不一致。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 个人档案资料")
public class AppUserProfileVO {

    @Schema(description = "用于页面展示的姓名；已绑定时为真实姓名加先生或女士，未绑定时固定为李**")
    private String displayName;

    @Schema(description = "脱敏后的真实姓名；未绑定时固定为李**")
    private String realName;

    @Schema(description = "是否已完成姓名和身份证绑定")
    private Boolean identityBound;

    @Schema(description = "身份证脱敏展示值；未绑定时为空")
    private String maskedIdCardNo;

    @Schema(description = "脱敏手机号")
    private String phone;

    @Schema(description = "脱敏邮箱；未绑定时为空")
    private String maskedEmail;

    @Schema(description = "注册时间，格式 yyyy-MM-dd HH:mm:ss")
    private String registeredAt;

    @Schema(description = "头像地址")
    private String avatar;

    @Schema(description = "当前用户昵称")
    private String username;
}
