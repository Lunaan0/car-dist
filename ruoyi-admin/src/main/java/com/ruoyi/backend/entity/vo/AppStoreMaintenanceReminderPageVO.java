package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@Schema(description = "门店端保养提醒分页数据")
public class AppStoreMaintenanceReminderPageVO {

    @Schema(description = "总条数", example = "28")
    private Long total;

    @Schema(description = "总页数", example = "3")
    private Long pages;

    @Schema(description = "当前页码", example = "1")
    private Integer current;

    @Schema(description = "每页条数", example = "10")
    private Integer size;

    @Schema(description = "列表数据")
    private List<AppStoreMaintenanceReminderVO> records;
}
