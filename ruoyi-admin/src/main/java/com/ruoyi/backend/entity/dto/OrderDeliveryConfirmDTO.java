package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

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

    @Schema(description = "实际交车的门店正式员工 dist_user.id；订单存在交付费时必填")
    private Long deliveryEmployeeUserId;
}
