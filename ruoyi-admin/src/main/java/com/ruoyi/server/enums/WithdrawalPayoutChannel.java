package com.ruoyi.server.enums;

import com.ruoyi.common.exception.ServiceException;

/**
 * 提现的实际出款通道。
 *
 * <p>审核状态不承担出款语义。银行卡线下付款和微信商家转账的外部单据、确认动作及
 * 成功依据完全不同，因此必须在提现单创建时冻结通道，禁止在已发起微信转账后自动切换。
 * 旧数据没有该字段时按银行卡通道兼容。</p>
 */
public enum WithdrawalPayoutChannel {
    BANK_TRANSFER("bank_transfer"),
    WECHAT_TRANSFER("wechat_transfer"),
    ALIPAY_TRANSFER("alipay_transfer");

    private final String value;

    WithdrawalPayoutChannel(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static WithdrawalPayoutChannel fromValue(String value) {
        if (value == null || value.isBlank()) {
            return BANK_TRANSFER;
        }
        for (WithdrawalPayoutChannel channel : values()) {
            if (channel.value.equalsIgnoreCase(value.trim())) {
                return channel;
            }
        }
        throw new ServiceException("不支持的提现出款通道");
    }
}
