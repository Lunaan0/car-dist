package com.ruoyi.server.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 不生成 toString，避免账号、实名和验证码落入日志。 */
@Getter
@Setter
public class AlipayPayoutAccountBindDTO {
    @NotBlank @Size(min = 3, max = 128)
    private String account;
    @NotBlank @Size(max = 80)
    private String realName;
    @NotBlank @Size(max = 12)
    private String smsCode;
}
