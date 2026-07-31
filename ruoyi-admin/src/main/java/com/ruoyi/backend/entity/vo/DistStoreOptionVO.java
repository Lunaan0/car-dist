package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 门店下拉选项，避免选择类接口返回推荐链和合同等内部字段。 */
@Data
public class DistStoreOptionVO {

    private Long id;
    private String storeName;
}
