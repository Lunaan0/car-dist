package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

@Data
public class DividendBatchVO {
    private Long id;
    private String batchNo;
    private LocalDate periodMonth;
    private String batchStatus;
    private Integer allocationCount;
    private Integer beneficiaryCount;
    private Long grossAmountCents;
    private Long taxAmountCents;
    private Long netAmountCents;
    private String settledBy;
    private LocalDateTime settledTime;
    private String batchMode;
    private String requestId;
    private Long referenceAmountCents;
    private Long version;
    private String remark;
    private Date createTime;
    private List<DividendBatchItemVO> items;
}
