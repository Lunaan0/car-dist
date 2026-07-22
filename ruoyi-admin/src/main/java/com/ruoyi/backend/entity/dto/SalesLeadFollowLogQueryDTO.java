package com.ruoyi.backend.entity.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 业务员客户实际跟进日志台账查询条件。 */
@Data
public class SalesLeadFollowLogQueryDTO {

    private Integer pageNum;
    private Integer pageSize;

    /** 客户姓名或手机号。 */
    private String keyword;

    /** 跟进方式编码：phone、wechat、visit、sms、other。 */
    private String followMethod;

    private LocalDateTime followedStartAt;
    private LocalDateTime followedEndAt;
}
