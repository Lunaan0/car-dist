package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/** 业务员佣金收益原始台账查询条件。 */
@Data
@Schema(description = "业务员佣金收益原始台账查询条件")
public class SalesmanCommissionIncomeQueryDTO {

    @Min(value = 1, message = "页码必须大于等于 1")
    @Schema(description = "页码，默认 1", example = "1")
    private Integer pageNum = 1;

    @Min(value = 1, message = "每页条数必须大于等于 1")
    @Max(value = 100, message = "每页条数不能超过 100")
    @Schema(description = "每页条数，默认 20，最大 100", example = "20")
    private Integer pageSize = 20;

    @Schema(description = "台账状态，可选 pending、available、settling、settled、withdrawing 或 withdrawn", example = "available")
    private String ledgerStatus;
}
