package com.ruoyi.backend.entity.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

/** 后台合同中心列表、统计和台账导出共用的筛选条件。 */
@Data
public class ContractManageQueryDTO {
    private Integer pageNum = 1;
    private Integer pageSize = 20;
    private String keyword;
    private String contractType;
    private String contractStatus;
    private String providerCode;
    private String archiveStatus;
    private String confirmSource;
    private Long companyId;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signedBegin;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signedEnd;
}
