package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单详情中的礼品公开数据。
 *
 * <p>该对象同时供后台订单详情和车主订单详情使用，刻意排除参考价、后台备注、
 * 创建账号和发放账号，避免内部管理信息进入 App 响应。</p>
 */
@Data
public class CarOrderGiftPublicVO {
    private Long id;
    private Long giftId;
    private String giftName;
    private String giftImageObjectKey;
    private String giftImage;
    private String specification;
    private Integer quantity;
    private String unit;
    private String issueStatus;
    private LocalDateTime issuedTime;
}
