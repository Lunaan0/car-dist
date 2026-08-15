package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 车主晋升时可选择的门店分公司。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "营销主管可申请加入的门店分公司")
public class AppMarketingManagerStoreVO {
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private String location;
    private String provinceName;
    private String cityName;
    private String districtName;
}
