package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 门店达标申请创建代理账号的独立申请事实。 */
@Data
@TableName("dist_store_agent_upgrade_application")
public class DistStoreAgentUpgradeApplication {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long storeId;
    private Long applicantUserId;
    private Integer qualifiedOrderCount;
    private Integer targetOrderCount;
    private String ruleVersion;
    private String targetLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
    private String status;
    private Long agentUserId;
    private Long companyId;
    private Long approverUserId;
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    private String rejectReason;
    private String activeKey;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
}
