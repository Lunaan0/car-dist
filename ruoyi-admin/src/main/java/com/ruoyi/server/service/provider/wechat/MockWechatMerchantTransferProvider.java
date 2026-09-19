package com.ruoyi.server.service.provider.wechat;

import com.ruoyi.server.config.WechatMerchantTransferProperties;
import com.ruoyi.server.entity.dto.WithdrawalTransferRequest;
import com.ruoyi.server.entity.vo.WithdrawalTransferResult;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** 仅测试开关开启时模拟微信待用户确认状态，绝不用于生产真实到账判定。 */
@Component
public class MockWechatMerchantTransferProvider implements WechatMerchantTransferProvider {
    private final WechatMerchantTransferProperties properties;

    public MockWechatMerchantTransferProvider(WechatMerchantTransferProperties properties) {
        this.properties = properties;
    }

    @Override public boolean isAvailable() {
        return properties.isEnabled() && properties.isMockEnabled() && properties.isNativeAppConfirmationSupported();
    }

    @Override public WithdrawalTransferResult create(WithdrawalTransferRequest request) {
        return WithdrawalTransferResult.builder().outBatchNo("MOCKB" + request.getWithdrawalId())
            .outDetailNo("MOCKD" + request.getWithdrawalId()).transferBillNo("MOCKT" + request.getWithdrawalId())
            .status("waiting_user_confirm").confirmationInfo("mock://wechat-transfer/" + request.getWithdrawalId())
            .expiresAt(LocalDateTime.now().plusMinutes(Math.max(1, properties.getUserConfirmExpireMinutes()))).build();
    }
    @Override public WithdrawalTransferResult query(WithdrawalTransferRequest request) {
        return WithdrawalTransferResult.builder().status("waiting_user_confirm").build();
    }
    @Override public WithdrawalTransferResult close(WithdrawalTransferRequest request) {
        return WithdrawalTransferResult.builder().status("closed").build();
    }
}
