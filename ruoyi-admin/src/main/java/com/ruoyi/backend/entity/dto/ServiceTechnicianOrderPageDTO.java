package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 技师详情中的服务订单与评价查询条件。 */
@Data
public class ServiceTechnicianOrderPageDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    /** MAINTENANCE、RESCUE；为空表示全部。 */
    private String orderType;
    private String orderStatus;
    /** ALL、REVIEWED、UNREVIEWED；为空视为 ALL。 */
    private String reviewStatus;
    @Min(value = 1, message = "评价评分范围为 1 到 5")
    @Max(value = 5, message = "评价评分范围为 1 到 5")
    private Integer score;
}
