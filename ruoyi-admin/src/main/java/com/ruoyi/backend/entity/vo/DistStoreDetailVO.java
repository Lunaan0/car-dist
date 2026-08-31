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
    /** 合同状态中文文案；contractStatus 保留编码供业务判断使用。 */
    private String contractStatusText;
    private String contractNo;
    private String contractUrl;
    private LocalDateTime signedTime;
    private String status;
    private String remark;
    private LocalDateTime createTime;
}
