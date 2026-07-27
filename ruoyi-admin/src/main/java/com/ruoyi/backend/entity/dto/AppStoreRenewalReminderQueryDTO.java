package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 门店端续保提醒分页查询条件。
 *
 * <p>基于 {@code car_insurance_policy.expiry_date} 字段按天数区间筛选，
 * tab 取值与前端续保提醒页面的三个标签一一对应。</p>
 */
@Data
@Schema(description = "门店端续保提醒分页查询条件")
public class AppStoreRenewalReminderQueryDTO {

    @Schema(description = "页码，从1开始", example = "1")
    @Min(value = 1, message = "页码不能小于1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数，默认10，最大100", example = "10")
    @Min(value = 1, message = "每页条数不能小于1")
    @Max(value = 100, message = "每页条数不能大于100")
    private Integer pageSize = 10;

    @Schema(description = "顶部筛选标签：expiring-即将到期(已过期或≤7天), within7-7天内到期, within30-30天内到期", example = "expiring")
    private String tab = "expiring";
}
