package com.ruoyi.backend.entity.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 车源后台实车库存维护参数。 */
@Data
public class CarVehicleAdminSaveDTO {
    private Long id;
    @NotNull(message = "所属车型版本不能为空")
    private Long variantId;
    @Size(max = 32, message = "VIN码不能超过32个字符")
    @NotBlank(message = "VIN码不能为空")
    private String vin;
    @NotBlank(message = "车辆颜色不能为空")
    @Size(max = 32, message = "车辆颜色不能超过32个字符")
    private String vehicleColor;
    private Long storeId;
    @NotBlank(message = "库存状态不能为空")
    private String inventoryStatus;
    private LocalDate productionDate;

    /** 管理端日期选择器以空格分隔的时间格式提交。 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;
    @Size(max = 255, message = "库存备注不能超过255个字符")
    private String remark;
}
