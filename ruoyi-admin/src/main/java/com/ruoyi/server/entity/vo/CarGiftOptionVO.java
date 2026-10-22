package com.ruoyi.server.entity.vo;

import lombok.Data;

/** 启用礼品选择项。 */
@Data
public class CarGiftOptionVO {
    private Long id;
    private String giftName;
    private String categoryName;
    private String imageObjectKey;
    private String imageUrl;
    private String specification;
    private String unit;
    private Long referencePriceCents;
}
