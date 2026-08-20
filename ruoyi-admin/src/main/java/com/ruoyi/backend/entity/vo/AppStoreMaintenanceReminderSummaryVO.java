package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 门店端保养提醒的互斥区间统计。
 *
 * <p>统计口径固定为剩余里程，不受车主个人提醒开关或提醒阈值影响。已到期和超期车辆
 * 都归入 300 公里内，使三个数字可以直接相加得到门店需跟进的提醒总数。</p>
 */
@Data
@Schema(description = "门店端保养提醒公里数分组统计")
public class AppStoreMaintenanceReminderSummaryVO {

    @Schema(description = "剩余里程不超过300公里的车辆数，包含已到期和超期", example = "8")
    private Long within300Total;

    @Schema(description = "剩余里程301至500公里的车辆数", example = "6")
    private Long from301To500Total;

    @Schema(description = "剩余里程501至1000公里的车辆数", example = "14")
    private Long from501To1000Total;
}
