package com.ruoyi.server.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 业务员跟进台账查询条件。
 *
 * <p>台账以计划为主记录，客户数据仅作为该计划的必要业务快照返回，
 * 不接受前端传入业务员或门店标识，数据归属始终由登录身份确定。</p>
 */
@Data
public class SalesLeadLedgerQueryDTO {

    private Integer pageNum;
    private Integer pageSize;
    /** 客户姓名或手机号关键字。 */
    private String keyword;
    /** 跟进计划状态编码：pending、completed、cancelled、overdue。 */
    private String planStatus;
    /** 跟进计划方式编码：phone、wechat、visit、sms、other。 */
    private String followMethod;
    /** 客户线索来源编码：manual、store_interest、order。 */
    private String source;
    private LocalDateTime plannedStartAt;
    private LocalDateTime plannedEndAt;
}
