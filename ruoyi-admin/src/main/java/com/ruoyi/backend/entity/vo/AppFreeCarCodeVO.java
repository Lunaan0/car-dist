package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AppFreeCarCodeVO {
    private Long redemptionId;
    private String applicationNo;
    private String code;
    private LocalDateTime expireTime;
    private Long storeId;
    private String storeName;
}
