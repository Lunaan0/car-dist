package com.ruoyi.server.service.provider.wechat;

import com.ruoyi.server.entity.dto.WithdrawalTransferRequest;
import com.ruoyi.server.entity.vo.WithdrawalTransferResult;

/**
 * 微信商家转账到零钱的基础设施契约。
 *
 * <p>此契约特意不暴露 {@code wx.requestMerchantTransfer} 等小程序 API。原生 App 的确认入口
 * 必须由已核验的微信官方能力返回；未返回时调用方只能继续使用银行卡通道。</p>
 */
public interface WechatMerchantTransferProvider {
    boolean isAvailable();
    WithdrawalTransferResult create(WithdrawalTransferRequest request);
    WithdrawalTransferResult query(WithdrawalTransferRequest request);
    WithdrawalTransferResult close(WithdrawalTransferRequest request);
}
