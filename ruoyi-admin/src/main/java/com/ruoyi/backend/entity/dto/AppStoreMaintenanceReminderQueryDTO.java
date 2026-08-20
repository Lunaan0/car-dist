package com.ruoyi.backend.entity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 门店端保养提醒分页查询条件。
 *
 * <p>门店端只按剩余保养里程分组，不复用车主个人的提醒阈值。三个区间互斥，
 * 以免同一车辆在门店待跟进列表和统计数字中重复出现。</p>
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

    @Schema(description = "剩余里程区间：within300-不超过300公里，from301To500-301至500公里，from501To1000-501至1000公里", example = "within300")
    @Pattern(regexp = "within300|from301To500|from501To1000", message = "保养提醒里程区间不合法")
    private String mileageRange = "within300";
}
