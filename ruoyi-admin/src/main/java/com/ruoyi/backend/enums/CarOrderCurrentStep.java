package com.ruoyi.backend.enums;

/**
 * @author Liuwl
 * @since 2026/7/3
 */

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * 当前所在步骤(0=在线下单,1=资料审核,2=金融办理,3=保险录入,4=上牌审核,5=放款审批,6=车辆整备,7=到店验车,8=尾款结算,9=提车归档)
 */
@Getter
public enum CarOrderCurrentStep {
    ONLINE_ORDER     (0, "在线下单", "下单"),
    DATA_AUDIT       (1, "资料审核", "资料"),
    FINANCE_HANDLE   (2, "金融办理", "金融"),
    INSURANCE_ENTRY  (3, "保险录入", "保险"),
    LICENSE_AUDIT    (4, "上牌审核", "上牌"),
    LOAN_APPROVAL    (5, "放款审批", "放款"),
    CAR_PREP         (6, "车辆整备", "整备"),
    CAR_INSPECTION   (7, "到店验车", "验车"),
    FINAL_PAYMENT    (8, "尾款结算", "结算"),
    CAR_DELIVERED    (9, "提车归档", "归档");

    @EnumValue
    @JsonValue
    private final int code;
    private final String desc;
    /** 流程节点时间线展示的简称，如"金融"、"保险"、"上牌"。 */
    private final String shortName;

    CarOrderCurrentStep(int code, String desc, String shortName) {
        this.code = code;
        this.desc = desc;
        this.shortName = shortName;
    }

    /** 根据code获取枚举 */
    public static CarOrderCurrentStep of(int code) {
        for (CarOrderCurrentStep step : values()) {
            if (step.code == code) {
                return step;
            }
        }
        return null;
    }

    /** 检查是否为最后一步 */
    public boolean isLastStep() {
        return this == CAR_DELIVERED;
    }

    /** 获取下一步 */
    public CarOrderCurrentStep next() {
        return of(this.code + 1);
    }

    /** 获取上一步 */
    public CarOrderCurrentStep prev() {
        return of(this.code - 1);
    }

    public static String getDesc(int code) {
        for (CarOrderCurrentStep step : values()) {
            if (step.code == code) {
                return step.desc;
            }
        }
        return null;
    }

    public static int getCode(String desc) {
        for (CarOrderCurrentStep step : values()) {
            if (step.desc.equals(desc)) {
                return step.code;
            }
        }
        return -1;
    }


    public static CarOrderCurrentStep getByDesc(String desc) {
        for (CarOrderCurrentStep step : values()) {
            if (step.desc.equals(desc)) {
                return step;
            }
        }
        return null;
    }


}
