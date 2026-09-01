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
    /** 推荐该门店的推广人；为空时代表没有推广归属。 */
    private Long referrerUserId;
    private String referrerName;
    private String referrerPhone;
    private String referrerRoleType;
    /** 优先取荐店记录冻结的来源门店，避免组织关系变化改写历史来源。 */
    private Long referrerStoreId;
    private String referrerStoreName;
    private String location;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Long referralRecordId;
    private String promotionRewardStatus;
    private String contractStatus;
    /** 合同状态中文文案；contractStatus 保留编码供筛选和业务判断使用。 */
    private String contractStatusText;
    private String contractNo;
    private String contractUrl;
    private Integer contractProofVersion;
    private LocalDateTime contractProofSubmittedAt;
    private Long contractAuditByUserId;
    private String contractAuditBy;
    private LocalDateTime contractAuditTime;
    private String contractAuditRemark;
    private LocalDateTime signedTime;
    private String status;
    private String remark;
    private LocalDateTime createTime;
}
