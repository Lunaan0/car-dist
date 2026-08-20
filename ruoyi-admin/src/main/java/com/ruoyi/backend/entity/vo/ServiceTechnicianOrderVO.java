package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 技师维保、救援订单统一历史行；评价仍是订单的原始字段快照。 */
@Data
public class ServiceTechnicianOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private String serviceSummary;
    private String orderStatus;
    private BigDecimal totalAmount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishTime;
    private String reviewed;
    private Integer reviewScore;
    private String reviewContent;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime reviewTime;
}
