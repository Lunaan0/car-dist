package com.ruoyi.backend.enums;

import lombok.Getter;

import java.util.List;

/** 一车一档的固定资料目录；声明顺序即接口展示顺序。 */
@Getter
public enum VehicleArchiveCategory {
    PURCHASE_CONTRACT("购车合同", true),
    FINANCE_MATERIAL("金融资料", false),
    APPROVAL_MATERIAL("审批资料", false),
    PURCHASE_INVOICE("购车发票", true),
    VEHICLE_CERTIFICATE("车辆合格证", true),
    ENVIRONMENTAL_LIST("环保清单", true),
    INSURANCE_POLICY("保险", true),
    TEMP_PLATE("临时车牌", true),
    FORMAL_PLATE("正式车牌", true),
    DRIVING_LICENSE("行驶证", true),
    REGISTRATION_CERTIFICATE("机动车登记证书（绿本）", true),
    MORTGAGE_CERTIFICATE("抵押凭证", false),
    DELIVERY_PHOTO("提车照片", true),
    DELIVERY_VIDEO("提车视频", true),
    DELIVERY_CONFIRMATION("交车确认书", true);

    public static final List<VehicleArchiveCategory> ORDERED = List.of(values());

    private final String displayName;
    private final boolean customerVisible;

    VehicleArchiveCategory(String displayName, boolean customerVisible) {
        this.displayName = displayName;
        this.customerVisible = customerVisible;
    }
}
