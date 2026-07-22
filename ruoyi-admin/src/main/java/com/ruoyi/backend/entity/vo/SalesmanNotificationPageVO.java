package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@Schema(description = "业务员通知分页数据")
public class SalesmanNotificationPageVO {

    private Long total;
    private Long pages;
    private Integer current;
    private Integer size;
    private Long unreadCount;
    private List<SalesmanNotificationVO> records;
}
