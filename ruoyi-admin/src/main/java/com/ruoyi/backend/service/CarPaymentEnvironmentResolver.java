package com.ruoyi.backend.service;

import com.ruoyi.backend.enums.PaymentEnvironment;
import com.ruoyi.common.exception.ServiceException;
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
        if (!StringUtils.hasText(value)) {
            /*
             * 模拟支付会允许当前登录人直接确认自己的交易成功，因此不能把“缺少配置”解释为 Mock。
             * 联调环境必须在系统参数中明确配置 payment.environment=mock，配置丢失时一律拒绝创建交易。
             */
            throw new ServiceException("支付环境未配置，请明确设置 payment.environment=mock 后再进行联调");
        }
        return PaymentEnvironment.fromValue(value);
    }
}
