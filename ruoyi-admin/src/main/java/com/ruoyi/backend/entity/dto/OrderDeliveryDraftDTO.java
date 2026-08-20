package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/** 保存门店交车草稿的入参。 */
@Data
public class OrderDeliveryDraftDTO {

    @NotNull(message = "实际交付时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deliveredTime;

    @NotNull(message = "交车工作人员不能为空")
    private Long deliveryEmployeeUserId;
}
