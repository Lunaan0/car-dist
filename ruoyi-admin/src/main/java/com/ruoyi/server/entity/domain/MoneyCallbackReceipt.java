package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

/** 每次接收的单向摘要与固定结果分类，不保存明文通知、签名、账户或请求头。 */
@Getter
@Setter
@TableName("money_callback_receipt")
public class MoneyCallbackReceipt {
    @TableId(type = IdType.AUTO) private Long id;
    private String provider;
    private String notificationKind;
    private String channelProfileId;
    private String inputDigest;
    private Long inputBytes;
    private String verificationStatus;
    private String resultCode;
    private Long eventId;
    private LocalDateTime receivedAt;
    private LocalDateTime verifiedAt;
}
