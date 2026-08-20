package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 礼品库分页查询参数。 */
@Data
public class CarGiftQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String giftName;
    private String categoryName;
    private String status;
}
