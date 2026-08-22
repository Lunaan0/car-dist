package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AppFreeCarStoreVO {
    private Long storeId;
    private String storeName;
    private String provinceName;
    private String cityName;
    private String districtName;
    private String address;
    private String phone;
    private Boolean available;
}
