package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 确认车辆实际交付的入参。
 *
 * <p>质保以此处登记的实际交付时间起算，不能使用订单创建时间代替。</p>
 */
@Data
public class OrderDeliveryConfirmDTO {

    @NotNull(message = "实际交付时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deliveredTime;
}
