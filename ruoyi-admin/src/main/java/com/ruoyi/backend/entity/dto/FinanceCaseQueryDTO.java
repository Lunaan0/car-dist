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
}
