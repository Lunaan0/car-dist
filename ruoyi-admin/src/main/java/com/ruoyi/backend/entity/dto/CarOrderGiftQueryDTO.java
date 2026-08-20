package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** 订单礼品记录分页查询参数。 */
@Data
public class CarOrderGiftQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private Long orderId;
    private String orderNo;
    private String customerKeyword;
    private String giftName;

    @Pattern(regexp = "pending|issued", message = "发放状态不合法")
    private String issueStatus;
}
