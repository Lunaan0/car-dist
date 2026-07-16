package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台确认购车款到账的入参。
 *
 * <p>付款确认与交付确认必须拆开保存，避免以交付动作倒推付款事实。</p>
 */
@Data
public class OrderPaymentConfirmDTO {

    @NotNull(message = "订单ID不能为空")
    private Long id;

    /** 未传时按服务器当前时间登记，传入时必须为过去或当前时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime paidTime;
}
