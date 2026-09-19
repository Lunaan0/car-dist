package com.ruoyi.server.service.provider.wechat;

import com.ruoyi.server.config.WechatMerchantTransferProperties;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.entity.dto.WithdrawalTransferRequest;
import com.ruoyi.server.entity.vo.WithdrawalTransferResult;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** 默认 Provider。没有完整商户证书或原生 App 确认能力时明确拒绝创建微信出款。 */
@Component
@Primary
@RequiredArgsConstructor
public class DisabledWechatMerchantTransferProvider implements WechatMerchantTransferProvider {
    private final WechatMerchantTransferProperties properties;

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public WithdrawalTransferResult create(WithdrawalTransferRequest request) {
        throw new ServiceException("微信提现暂未配置可用的原生 App 确认能力，请选择银行卡提现");
    }

    @Override public WithdrawalTransferResult query(WithdrawalTransferRequest request) { return unavailable(); }
    @Override public WithdrawalTransferResult close(WithdrawalTransferRequest request) { return unavailable(); }

    private WithdrawalTransferResult unavailable() {
        throw new ServiceException("微信商家转账服务未启用");
    }
}
