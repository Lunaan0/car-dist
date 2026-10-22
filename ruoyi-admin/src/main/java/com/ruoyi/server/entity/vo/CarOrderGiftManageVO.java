package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台订单礼品记录列表数据。 */
@Data
public class CarOrderGiftManageVO {
    private Long id;
    private Long orderId;
    private String orderNo;
    private String orderStatus;
    private String customerName;
    private String customerPhone;
    private Long storeId;
    private String storeName;
    private Long giftId;
    private String giftName;
    private String giftImageObjectKey;
    private String giftImage;
    private String specification;
    private String unit;
    private Long referencePriceCents;
    private Integer quantity;
    private String issueStatus;
    private LocalDateTime issuedTime;
    private Long issuedBySysUserId;
    private String issuedByName;
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
