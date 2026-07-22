package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** App 端用户绑定或更换银行卡的请求参数。 */
@Data
@Schema(description = "App 用户绑定银行卡参数")
public class AppUserBankCardBindDTO {

    @NotBlank(message = "开户人姓名不能为空")
    @Schema(description = "开户人姓名", example = "张三")
    private String cardHolder;

    @NotBlank(message = "开户银行不能为空")
    @Schema(description = "开户银行名称", example = "中国工商银行")
    private String bankName;

    @NotBlank(message = "银行卡号不能为空")
    @Pattern(regexp = "^[0-9]{12,30}$", message = "银行卡号格式不正确")
    @Schema(description = "银行卡完整卡号，仅在绑定或更换时提交", example = "6222021234567890123")
    private String bankCardNo;

    @NotBlank(message = "短信验证码不能为空")
    @Schema(description = "当前绑定手机号收到的短信验证码", example = "123456")
    private String smsCode;
}
