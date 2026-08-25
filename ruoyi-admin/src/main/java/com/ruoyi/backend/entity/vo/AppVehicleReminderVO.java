package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 当前车辆提醒原始数据")
public class AppVehicleReminderVO {

    @Schema(description = "当前用户最后一笔已完成汽车订单 ID")
    private Long orderId;

    @Schema(description = "付款方式：full 全款，loan 贷款，free_car 免费车（仅赠车订单）")
    private String paymentType;

    @Schema(description = "下期还款期数")
    private Integer nextRepaymentPeriodNo;

    @Schema(description = "下期应还日期")
    private LocalDate nextRepaymentDate;

    @Schema(description = "下期应还金额，单位分")
    private Long nextRepaymentAmountCents;

    @Schema(description = "下期还款记录状态：unpaid 未还，overdue 逾期")
    private String nextRepaymentStatus;

    @Schema(description = "月供收款方：bank 银行，company 公司")
    private String repaymentRecipientType;

    @Schema(description = "贷款机构，来源于订单关联金融档案")
    private String repaymentInstitutionName;

    @Schema(description = "贷款总期数，来源于订单关联金融档案")
    private Integer repaymentTotalPeriods;

    @Schema(description = "金融档案状态")
    private String financeStatus;

    @Schema(description = "预计放款日期")
    private LocalDate expectedFundingDate;

    @Schema(description = "当前行驶里程，单位公里")
    private Integer currentMileageKm;

    @Schema(description = "里程数据更新时间")
    private LocalDateTime mileageUpdateTime;

    @Schema(description = "里程来源：user、store、maintenance 或 iot")
    private String mileageSource;

    @Schema(description = "距离下次保养的剩余里程，单位公里")
    private Integer maintenanceRemainingKm;

    @Schema(description = "下次保养里程，单位公里；由当前里程与剩余里程相加得到")
    private Integer nextMaintenanceMileageKm;

    @Schema(description = "当前保单到期日期")
    private LocalDate insuranceExpireDate;

    @Schema(description = "当前保单距离到期的天数，由服务端按保单到期日计算")
    private Integer insuranceExpireDays;
}
