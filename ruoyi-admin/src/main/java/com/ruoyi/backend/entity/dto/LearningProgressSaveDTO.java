package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/** App 上报学习进度的幂等参数。 */
@Data
public class LearningProgressSaveDTO {

    @NotNull(message = "学习进度不能为空")
    @Min(value = 0, message = "学习进度不能小于0")
    @Max(value = 100, message = "学习进度不能大于100")
    private Integer progressPercent;

    @DecimalMin(value = "0", message = "学习位置不能小于0")
    private BigDecimal lastPosition;

    private Boolean completed;
}

