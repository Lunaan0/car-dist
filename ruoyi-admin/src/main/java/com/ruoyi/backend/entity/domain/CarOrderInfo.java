package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.CarOrderCurrentStep;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 新车订单算价信息
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("car_order_info")
public class CarOrderInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 关联dist_order.id
     */
    @TableId(value = "order_id", type = IdType.AUTO)
    private Long orderId;

    /**
     * 客户姓名
     */
    private String customerName;

    /**
     * 客户手机号
     */
    private String customerPhone;

    /**
     * 车型配置版本ID
     */
    private Long variantId;

    /**
     * 车辆颜色
     */
    private String vehicleColor;

    /**
     * 车辆VIN码
     */
    private String vin;

    /**
     * 购车日期
     */
    private LocalDate purchaseDate;

    /**
     * 当前行驶里程(km)
     */
    private Integer mileageKm;

    /**
     * 里程更新时间
     */
    private LocalDateTime mileageUpdateTime;

    /**
     * 里程来源:user-用户录入,store-门店录入,maintenance-保养记录,iot-车机同步
     */
    private String mileageSource;

    /**
     * 保险到期日期
     */
    private LocalDate insuranceExpireDate;

    /**
     * 车辆售价（分）
     */
    private Long carPriceCents;

    /**
     * 首付金额（分）
     */
    private Long downPaymentCents;

    /**
     * 贷款金额（分）
     */
    private Long loanAmountCents;

    /**
     * 月供金额（分）
     */
    private Long monthlyPaymentCents;

    /**
     * 落地总价（分）
     */
    private Long totalCents;

    /**
     * 首付比例(%)
     */
    private Integer downPaymentRatio;

    /**
     * 贷款年限
     */
    private Integer loanYears;

    /**
     * 当前所在步骤(0=在线下单,1=资料审核,2=金融办理,3=保险录入,4=上牌审核,5=放款审批,6=车辆整备,7=到店验车,8=尾款结算,9=提车归档)
     */
    private CarOrderCurrentStep currentStep;

    /**
     * 预计还需完成天数
     */
    private Integer estimatedFinishDays;

    /**
     * 当前跟进人ID(dist_user.id)
     */
    private Long followerId;

    /**
     * 当前跟进人姓名
     */
    private String followerName;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 下次月供还款日期(如2026-06-28),全款购车则为NULL
     */
    private LocalDate nextPaymentDate;

    /**
     * 保养剩余公里数(如320),NULL或0表示无需提示
     */
    private Integer maintenanceRemainingKm;

    /**
     * 车险剩余天数(如28),负数表示已过期,NULL表示未录入
     */
    private Integer insuranceExpireDays;
    /**
     * 已还期数
     */
    private Integer paidPeriods;

    /**
     * 剩余待还本金（单位：分）
     */
    private Long remainingPrincipalCents;

    /**
     * 最近一次还款日期
     */
    private LocalDate lastPaymentDate;

    /**
     * 贷款银行/金融机构
     */
    private String repaymentBank;

    /**
     * 还款状态：repaying-还款中，settled-已结清，overdue-逾期
     */
    private String repaymentStatus;


}
