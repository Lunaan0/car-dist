package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 车主贷款还款概览")
public class AppRepaymentOverviewVO {

    @Schema(description = "有效且尚未结清的贷款数量")
    private Integer activeLoanCount;

    @Schema(description = "还款日最近的一笔贷款；没有有效贷款时为空")
    private AppOrderRepaymentDetailVO nearestDueLoan;

    @Schema(description = "全部有效且尚未结清的贷款，按最近还款日升序排列")
    private List<AppOrderRepaymentDetailVO> loans;
}
