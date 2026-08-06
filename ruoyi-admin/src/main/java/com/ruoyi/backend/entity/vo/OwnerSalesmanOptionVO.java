package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 后台调整归属时使用的有效业务员选项。 */
@Data
public class OwnerSalesmanOptionVO {

    private Long salesmanUserId;
    private String username;
    private String realName;
    private String phone;
    private Long storeId;
    private String storeName;
}
