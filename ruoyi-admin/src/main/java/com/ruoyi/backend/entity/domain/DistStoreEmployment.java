package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 门店正式任职关系；营销主管由已归档的门店合作协议激活。 */
@Data
@TableName("dist_store_employment")
public class DistStoreEmployment {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long storeId;
    private String employmentType;
    private String employmentStatus;
    private Long sourceContractRecordId;
    private String contractNo;
    private LocalDateTime effectiveAt;
    private LocalDateTime expireAt;
    private LocalDateTime terminatedAt;
    private Long approvedBy;
    private LocalDateTime approvedAt;
    private String terminationReason;
    private Integer version;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
