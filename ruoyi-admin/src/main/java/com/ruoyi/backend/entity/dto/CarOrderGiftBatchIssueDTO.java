package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 同一订单多项礼品批量确认发放参数。 */
@Data
public class CarOrderGiftBatchIssueDTO {
    @NotNull(message = "购车订单不能为空")
    private Long orderId;

    @NotEmpty(message = "请选择待发放礼品")
    private List<Long> ids;

    private LocalDateTime issuedTime;
}
