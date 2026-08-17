package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 财务后台提现申请列表查询条件。 */
@Data
public class FinanceWithdrawalQueryDTO {

    private Integer pageNum = 1;
    private Integer pageSize = 20;
    /** 业务通知深链使用的精确申请 ID；与普通单号模糊查询可以同时存在。 */
    private Long id;
    /** 支持按完整或部分申请单号查询，便于财务根据凭证快速定位。 */
    private String withdrawalNo;
    /** 支持按申请人姓名模糊查询。 */
    private String applicantName;
    /** 提现审核状态：pending、approved、rejected、paid 或 cancelled。 */
    private String auditStatus;
}
