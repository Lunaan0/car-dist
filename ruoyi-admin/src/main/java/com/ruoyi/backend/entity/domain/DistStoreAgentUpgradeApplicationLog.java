package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("dist_store_agent_upgrade_application_log")
public class DistStoreAgentUpgradeApplicationLog {
    @TableId(value = "id", type = IdType.AUTO) private Long id;
    private Long applicationId;
    private String eventType;
    private Long operatorUserId;
    private String detail;
    private LocalDateTime createTime;
}
