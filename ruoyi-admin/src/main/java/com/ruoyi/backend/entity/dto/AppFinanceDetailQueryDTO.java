package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 门店端收益明细查询条件。
 *
 * <p>该查询直接服务于门店端财务中心的“近期收益概览详情”页面，筛选项与页面保持一致：
 * 顶部 Tab、收益类型、月份范围。所有字段都允许为空，服务层会补默认值并校验非法入参。</p>
 */
@Data
@Schema(description = "门店端收益明细查询条件")
public class AppFinanceDetailQueryDTO {

    @Schema(description = "顶部 Tab：income 收入明细、expense 支出明细、settled 已结算、pending 待结算", example = "income")
    private String tab = "income";

    @Schema(description = "收益类型：all 全部、order 订单收入、commission 佣金收入、referral 直推奖励、other 其他收入", example = "all")
    private String type = "all";

    @Schema(description = "月份范围：current 本月、last 上月、3months 近三个月", example = "current")
    private String month = "current";

    @Schema(description = "页码，从1开始", example = "1")
    @Min(value = 1, message = "页码不能小于1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数，默认20，最大100", example = "20")
    @Min(value = 1, message = "每页条数不能小于1")
    @Max(value = 100, message = "每页条数不能大于100")
    private Integer pageSize = 20;
}
