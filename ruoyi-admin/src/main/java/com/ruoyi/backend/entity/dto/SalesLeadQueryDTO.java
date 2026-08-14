package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 业务员 App 线索列表查询条件。 */
@Data
public class SalesLeadQueryDTO {
    private Integer pageNum;
    private Integer pageSize;
    private String keyword;
    /** 仅查询待跟进和跟进中的活动意向客户。 */
    private Boolean activeOnly;
    private String source;
    private String leadLevel;
    private String leadStatus;
    private Long desiredCarModelId;
    /** 是否查询当前门店尚未分配负责人的线索。 */
    private Boolean unassignedOnly;
}
