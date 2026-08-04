package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 区域代理晋升事实。达到门槛后只升级不自动降级，门店减少仅更新统计值。
 */
@Data
@TableName("dist_region_qualification")
public class DistRegionQualification {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long agentUserId;
    private String agencyLevel;
    private String provinceName;
    private String cityName;
    private String districtName;
    private Integer effectiveStoreCount;
    private Integer thresholdStoreCount;
    private String qualificationStatus;
    private Boolean noDowngrade;
    private Long sourceContractRecordId;
    private LocalDateTime firstQualifiedAt;
    private LocalDateTime effectiveAt;
    private LocalDateTime lastEvaluatedAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
