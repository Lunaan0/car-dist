package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台门店详情，仅包含详情页允许展示的门店业务字段。 */
@Data
public class DistStoreDetailVO {

    private Long id;
    private String storeName;
    private Long userId;
    private String location;
    private String contractStatus;
    private String contractNo;
    private String contractUrl;
    private LocalDateTime signedTime;
    private String status;
    private String remark;
    private LocalDateTime createTime;
}
