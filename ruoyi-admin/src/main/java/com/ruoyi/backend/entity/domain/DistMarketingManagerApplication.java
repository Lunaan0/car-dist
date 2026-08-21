package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 营销主管一次申请的冻结记录。
 *
 * <p>角色表只表达当前资格，本表一经创建不复用，用于保留重新申请前的门店、达标进度和审核事实。</p>
 */
@Data
@TableName("dist_marketing_manager_application")
public class DistMarketingManagerApplication {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String applicantName;
    private String username;
    private String phone;
    private String baseRole;
    private Long companyId;
    private String companyName;
    private Long storeId;
    private String storeName;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private String applicationStatus;
    private Long approverId;
    private String approverName;
    private LocalDateTime appliedAt;
    private LocalDateTime reviewedAt;
    private String rejectReason;
    private Long contractRecordId;
    private String contractNo;
    private String contractStatus;
    private LocalDateTime contractSignedAt;
    private LocalDateTime effectiveAt;
    /** app_submission/legacy_initialization。 */
    private String sourceType;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
