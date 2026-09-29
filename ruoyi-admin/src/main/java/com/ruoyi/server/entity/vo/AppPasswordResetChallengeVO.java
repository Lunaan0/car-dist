package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "App 忘记密码账号选择凭证")
public class AppPasswordResetChallengeVO {
    @Schema(description = "短时一次性密码重置凭证")
    private String resetToken;

    @Schema(description = "该手机号可重置的账号候选列表")
    private List<AppLoginAccountOptionVO> accountOptions;
}
