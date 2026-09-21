package com.ruoyi.server.entity.vo;

import com.ruoyi.server.entity.domain.DistUser;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;

@Data
@Schema(description = "App 登录返回信息；已注册用户的实名资料仅返回脱敏值，openid、unionid 和密码不会通过用户资料下发")
public class AppLoginVo {

    @Schema(description = "登录 token，后续请求通过 App-Authorization 头传递")
    private String token;

    @Schema(description = "是否需要注册，true 表示新用户需要补充注册信息", example = "false")
    private Boolean needRegister;

    @Schema(description = "是否需要验证手机号并绑定已有车主账号")
    private Boolean needBind;

    @Schema(description = "移动 App 微信登录的一次性待绑定凭证")
    private String pendingAuthToken;

    @Schema(description = "移动 App 微信注册的一次性注册凭证")
    private String registrationToken;

    @Schema(description = "是否等待门店同意加入；为 true 时不会签发登录 token", example = "false")
    private Boolean pendingApproval;

    @Schema(description = "本次登录应进入的 App 端角色；同一晋升账号微信登录返回 owner，手机号密码登录返回 salesman")
    private String appRole;

    @Schema(description = "微信小程序新用户注册兼容字段；移动 App 首次绑定不返回 openid")
    private String openid;

    @Schema(description = "已注册用户安全副本；真实姓名脱敏，头像为对象键")
    private DistUser distUser;

    private Boolean needAccountSelection;
    private String loginChallengeToken;
    private List<AppLoginAccountOptionVO> accountOptions;
}
