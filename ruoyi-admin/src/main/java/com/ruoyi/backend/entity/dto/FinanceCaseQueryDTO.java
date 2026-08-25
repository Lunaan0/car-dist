package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 金融档案后台检索条件。 */
@Data
public class FinanceCaseQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String status;
    private String institutionName;
    private String orderNo;

    /** 订单付款方式：loan 为贷款订单，full 为全款订单，free_car 为免费车订单；未传时沿用全部查询。 */
    private String paymentType;
}
