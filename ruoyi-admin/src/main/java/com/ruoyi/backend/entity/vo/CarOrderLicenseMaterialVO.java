package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 牌证资料台账展示对象。 */
@Data
public class CarOrderLicenseMaterialVO {
    private Long id;
    private String materialType;
    /** 上传来源：STAFF 后台经办人上传，CUSTOMER 客户 App 上传。 */
    private String materialSource;
    /** 审核目标：MATERIAL 普通资料明细，OWNER_SELECTION 客户自主选号结果。 */
    private String reviewTarget;
    private String fileName;
    private String objectKey;
    private String contentType;
    private Long fileSize;
    private String reviewStatus;
    private String reviewRemark;
    private String reviewedBy;
    private LocalDateTime reviewedTime;
    private LocalDateTime createTime;
}
