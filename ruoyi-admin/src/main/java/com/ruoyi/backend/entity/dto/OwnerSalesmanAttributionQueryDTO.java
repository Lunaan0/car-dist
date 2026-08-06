package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 车主分佣业务员归属后台分页查询条件。 */
@Data
public class OwnerSalesmanAttributionQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 同时匹配车主姓名、账号和手机号。 */
    private String ownerKeyword;

    /** 同时匹配业务员姓名、账号和手机号。 */
    private String salesmanKeyword;

    private Long storeId;

    private String sourceType;

    private Boolean permanent;

    /** true=已有归属，false=尚无归属，null=全部。 */
    private Boolean attributed;
}
