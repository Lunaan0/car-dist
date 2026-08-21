package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.Map;

/** 后台合同中心统计值；Map 的 key 均是可供前端转换的原始枚举编码。 */
@Data
public class ContractManageSummaryVO {
    private long total;
    private Map<String, Long> contractStatusCounts;
    private Map<String, Long> contractTypeCounts;
    private Map<String, Long> archiveStatusCounts;
}
