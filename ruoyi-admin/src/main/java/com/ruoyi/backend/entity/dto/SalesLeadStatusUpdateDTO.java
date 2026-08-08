package com.ruoyi.backend.entity.dto;

import com.ruoyi.backend.enums.SalesLeadStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 业务员更新自己负责线索的状态。
 *
 * <p>支持将原始线索转为意向客户，或将仍活动的线索标记流失；成交状态由购车订单同步，跟进中状态由创建或执行计划驱动，
 * 避免客户端绕过真实业务动作伪造状态流转。</p>
 */
@Data
public class SalesLeadStatusUpdateDTO {

    @NotNull(message = "线索状态不能为空")
    private SalesLeadStatus leadStatus;

    @Size(max = 500, message = "流失原因不能超过500个字符")
    private String invalidReason;
}
