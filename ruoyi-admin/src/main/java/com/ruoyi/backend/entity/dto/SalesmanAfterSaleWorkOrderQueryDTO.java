package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 业务员端售后履约工单查询条件。归属范围由服务端根据车主业务员归属表确定。 */
@Data
public class SalesmanAfterSaleWorkOrderQueryDTO {

    @Min(value = 1, message = "页码必须大于 0")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页数量必须大于 0")
    @Max(value = 50, message = "每页数量不能超过 50")
    private Integer pageSize = 10;

    /** 工单号、车主姓名或手机号。 */
    private String keyword;

    /** 统一状态：pending、service、completed、canceled。 */
    private String status;
}
