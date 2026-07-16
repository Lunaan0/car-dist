package com.ruoyi.backend.entity.dto;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
@Data
public class AfterSaleMaintenanceCompleteDTO {
    @NotNull(message = "维保工单不能为空") private Long maintenanceOrderId;
    @NotNull(message = "购车订单不能为空") private Long carOrderId;
    @NotNull(message = "当前里程不能为空") @Min(value = 0, message = "当前里程不能小于0") private Integer mileageKm;
    @NotNull(message = "下次建议保养里程不能为空") @Min(value = 0, message = "下次建议保养里程不能小于0") private Integer nextMaintenanceMileageKm;
    @Size(max = 500, message = "完工说明不能超过500个字符") private String content;
}
