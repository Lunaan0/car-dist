package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "门店端保养提醒列表项")
public class AppStoreMaintenanceReminderVO {

    @Schema(description = "保养计划ID，作为列表主键", example = "1001")
    private Long planId;

    @Schema(description = "订单ID", example = "2001")
    private Long orderId;

    @Schema(description = "车主用户ID", example = "3001")
    private Long customerId;

    @Schema(description = "客户姓名", example = "李先生")
    private String customerName;

    @Schema(description = "车牌号，未上牌时为空", example = "浙A12345")
    private String plateNo;

    @Schema(description = "车型名称", example = "星润 M5")
    private String modelName;

    @Schema(description = "车型版本名称", example = "尊享版")
    private String variantName;

    @Schema(description = "当前登记里程，单位公里", example = "9800")
    private Integer currentMileageKm;

    @Schema(description = "下一次计划保养里程，单位公里", example = "10000")
    private Integer targetMileageKm;

    @Schema(description = "距离下一次保养的剩余里程，负数表示超期，单位公里", example = "200")
    private Integer remainingMileageKm;

    @Schema(description = "当前里程最后登记时间")
    private java.time.LocalDateTime mileageUpdateTime;

    @Schema(description = "客户头像地址", example = "https://example.com/avatar.png")
    private String avatar;
}
