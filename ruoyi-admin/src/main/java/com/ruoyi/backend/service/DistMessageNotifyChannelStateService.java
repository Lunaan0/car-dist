package com.ruoyi.backend.service;

import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 外部通知渠道的独立状态机。
 *
 * <p>渠道占用和最终结果必须在业务消费者事务之外提交。否则短信供应商已经受理后，外层事务回滚会抹掉
 * 本地“发送中”标记，重投消息便会再次发送同一条短信。{@code unknown} 表示调用结果无法确定，
 * 只能由运营核对供应商记录后人工处理，绝不能自动重发。</p>
 */
@Service
@RequiredArgsConstructor
public class DistMessageNotifyChannelStateService {
    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_SENDING = "sending";
    public static final String STATUS_SUCCEEDED = "succeeded";
    public static final String STATUS_FAILED = "failed";
    public static final String STATUS_UNKNOWN = "unknown";

    private final DistMessageNotifyLogMapper notifyLogMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String tryClaimSms(Long logId, String templateCode) {
        // 外部调用超时无法证明供应商没有受理。先把过期 sending 收敛为 unknown，
        // 再尝试占用，保证任何自动路径都不会重复发送结果不确定的短信。
        notifyLogMapper.expireSmsSendingChannel(logId);
        String token = UUID.randomUUID().toString();
        return notifyLogMapper.claimSmsChannel(logId, token, templateCode) == 1 ? token : null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean completeSms(Long logId, String claimToken, boolean succeeded, String code, String bizId, String message) {
        return notifyLogMapper.completeSmsChannel(logId, claimToken,
            succeeded ? STATUS_SUCCEEDED : STATUS_FAILED, code, bizId, abbreviate(message)) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markSmsUnknown(Long logId, String claimToken, String error) {
        return notifyLogMapper.completeSmsChannel(logId, claimToken, STATUS_UNKNOWN, null, null, abbreviate(error)) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String tryClaimWechat(Long logId, String templateId) {
        // 微信订阅授权可能是一次性的，发送租约过期后只能人工核对，不能自动再扣一次授权。
        notifyLogMapper.expireWechatSendingChannel(logId);
        String token = UUID.randomUUID().toString();
        return notifyLogMapper.claimWechatChannel(logId, token, templateId) == 1 ? token : null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean completeWechat(Long logId, String claimToken, boolean succeeded, String message) {
        return notifyLogMapper.completeWechatChannel(logId, claimToken,
            succeeded ? STATUS_SUCCEEDED : STATUS_FAILED, abbreviate(message)) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean markWechatUnknown(Long logId, String claimToken, String error) {
        return notifyLogMapper.completeWechatChannel(logId, claimToken, STATUS_UNKNOWN, abbreviate(error)) == 1;
    }

    private String abbreviate(String value) {
        if (value == null || value.length() <= 500) {
            return value;
        }
        return value.substring(0, 500);
    }
}
