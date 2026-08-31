package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DistStoreManageVo {

    private Long id;
    private String storeName;
    private Long userId;
    private String managerName;
    private String managerPhone;
    private String location;
    private String contractStatus;
    /** 合同状态中文文案；contractStatus 保留编码供筛选和业务判断使用。 */
    private String contractStatusText;
    private String contractNo;
    private String contractUrl;
    private LocalDateTime signedTime;
    private String status;
    private String remark;
    private LocalDateTime createTime;
}
