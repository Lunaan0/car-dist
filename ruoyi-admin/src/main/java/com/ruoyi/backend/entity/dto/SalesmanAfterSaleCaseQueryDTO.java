package com.ruoyi.backend.entity.dto;

import lombok.Data;

/**
 * 业务员端售后案件原始数据查询条件。
 *
 * <p>业务员归属不允许由客户端传入，始终根据当前登录账号关联其成交订单的推广人确定。</p>
 */
@Data
public class SalesmanAfterSaleCaseQueryDTO {

    private Integer pageNum;

    private Integer pageSize;

    /** 案件编号、标题或原始案件内容关键字。 */
    private String keyword;

    private String caseType;

    private String caseStatus;
}
