package com.ruoyi.backend.service;

import com.ruoyi.backend.enums.PaymentEnvironment;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 从若依参数缓存读取支付环境。
 *
 * <p>每次创建支付流水均读取该值，因此在“系统管理-参数设置”修改 payment.environment 后会立即生效；
 * 支付流水会同时固化当时的环境，历史交易不会被后续环境切换误判。</p>
 */
@Component
@RequiredArgsConstructor
public class CarPaymentEnvironmentResolver {

    public static final String CONFIG_KEY = "payment.environment";

    private final ISysConfigService configService;

    public PaymentEnvironment resolve() {
        String value = configService.selectConfigByKey(CONFIG_KEY);
        return StringUtils.hasText(value) ? PaymentEnvironment.fromValue(value) : PaymentEnvironment.MOCK;
    }
}
