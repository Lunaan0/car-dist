package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * App 订单流程原始数据。
 *
 * <p>流程节点状态和时间直接来自订单详情及流程日志，页面负责组合节点展示。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 订单流程原始数据")
public class AppOrderFlowVO {

    private Long orderId;
    private String orderNo;
    private String modelName;
    private String variantName;
    private Integer currentStep;
    private Integer estimatedFinishDays;
    private String followerName;
    private String orderStatus;

    @ArraySchema(schema = @Schema(description = "订单流程日志", implementation = FlowLogRawVO.class))
    private List<FlowLogRawVO> flowLogs;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "订单流程日志原始数据")
    public static class FlowLogRawVO {
        private Long id;
        private Long orderId;
        private Integer stepCode;
        private String stepDesc;
        private String stepStatus;
        private LocalDateTime completedTime;
        private Long operatorId;
        private String operatorName;
        private String remark;
        private LocalDateTime createTime;
    }
}
