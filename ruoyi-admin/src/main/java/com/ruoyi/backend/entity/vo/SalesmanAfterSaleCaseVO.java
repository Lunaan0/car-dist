package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Date;

/**
 * 业务员端可见的售后案件原始业务字段。
 *
 * <p>业务员只能跟进自己推广成交客户的案件，因此不返回客户、订单、履约人员和后台经办人的内部关联 ID。
 * 案件来源类型和状态仍保留原始编码，由客户端决定展示文案。</p>
 */
@Data
public class SalesmanAfterSaleCaseVO {

    private Long id;
    private String caseNo;
    private String caseType;
    private String sourceOrderType;
    private String title;
    private String content;
    private String priority;
    private String caseStatus;
    private LocalDateTime slaDueTime;
    private LocalDateTime closedTime;
    private Date createTime;
    private Date updateTime;
}
