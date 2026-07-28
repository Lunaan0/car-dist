package com.ruoyi.backend.enums;

import com.ruoyi.common.exception.ServiceException;

/**
 * 支付渠道运行环境。
 *
 * <p>微信支付 V3 不提供无需商户号、证书和 APIv3 密钥即可使用的独立沙箱，因此本系统只将
 * {@link #MOCK} 作为本地联调环境。生产通道必须在凭证完整且经过单独联调后才允许启用。</p>
 */
public enum PaymentEnvironment {

    MOCK("mock"),
    WECHAT_PROD("wechat_prod");

    private final String value;

    PaymentEnvironment(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static PaymentEnvironment fromValue(String value) {
        for (PaymentEnvironment environment : values()) {
            if (environment.value.equalsIgnoreCase(value == null ? "" : value.trim())) {
                return environment;
            }
        }
        throw new ServiceException("支付环境配置不合法，仅支持 mock 或 wechat_prod");
    }
}
