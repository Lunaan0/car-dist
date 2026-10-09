package com.ruoyi.server.entity.vo;

import java.time.LocalDateTime;

/** 绑定只验证当前手机号及本地实名，渠道最终校验在出款时完成，不能标为已通过支付宝认证。 */
public record PayoutAccountVO(Long id, String provider, String environment, Long revision,
                             String maskedAccount, String maskedRealName, LocalDateTime updatedAt) { }
