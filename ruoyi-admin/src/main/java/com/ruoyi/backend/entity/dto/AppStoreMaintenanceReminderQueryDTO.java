package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 门店端保养提醒分页查询条件。
 *
 * <p>当前业务库尚未沉淀“下次保养到期日”，门店页的筛选仍以订单车辆档案里的
 * {@code maintenanceRemainingKm} 为主，并把前端的 expiring/within7/within30
 * 三个标签映射为不同的剩余里程区间。</p>
 */
@Data
@Schema(description = "门店端保养提醒分页查询条件")
public class AppStoreMaintenanceReminderQueryDTO {

    @Schema(description = "页码，从1开始", example = "1")
    @Min(value = 1, message = "页码不能小于1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数，默认10，最大100", example = "10")
    @Min(value = 1, message = "每页条数不能小于1")
    @Max(value = 100, message = "每页条数不能大于100")
    private Integer pageSize = 10;

    @Schema(description = "顶部筛选标签：expiring-已超提醒里程，within7-提醒阈值内，within30-扩展关注范围", example = "expiring")
    private String tab = "expiring";
}
