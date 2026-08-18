package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/** 维保预约改期发起参数。 */
@Data
public class MaintenanceAppointmentChangeCreateDTO {
    @NotNull(message = "拟改预约日期不能为空")
    private LocalDate appointmentDate;

    @NotBlank(message = "拟改预约时段不能为空")
    private String appointmentTime;

    @NotBlank(message = "改期原因不能为空")
    @Size(max = 500, message = "改期原因不能超过 500 个字符")
    private String reason;
}
