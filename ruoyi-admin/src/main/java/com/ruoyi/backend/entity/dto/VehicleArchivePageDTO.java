package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 后台一车一档分页筛选条件。 */
@Data
public class VehicleArchivePageDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String orderNo;
    private String orderStatus;
    private String customerName;
    private String customerPhone;
}
