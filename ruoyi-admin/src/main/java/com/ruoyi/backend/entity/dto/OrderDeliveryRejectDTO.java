package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 车主退回交车资料的入参。 */
@Data
public class OrderDeliveryRejectDTO {

    @NotBlank(message = "交车问题说明不能为空")
    @Size(max = 500, message = "交车问题说明不能超过500字")
    private String reason;
}
