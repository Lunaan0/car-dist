package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 牌证资料台账展示对象。 */
@Data
public class CarOrderLicenseMaterialVO {
    private Long id;
    private String materialType;
    private String fileName;
    private String objectKey;
    private String reviewStatus;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
    private LocalDateTime createTime;
}
