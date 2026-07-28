package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 技师端订单列表分页参数。 */
@Data
public class TechnicianOrderQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
}
