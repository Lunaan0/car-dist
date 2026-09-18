package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

/** 区域经营协议受控重建结果；旧合同仍保留在合同台账中供审计。 */
@Data
@Builder
public class RegionPromotionContractRebuildVO {
    private Long oldRecordId;
    private Long newRecordId;
    private Long applicationId;
    private String contractStatus;
}
