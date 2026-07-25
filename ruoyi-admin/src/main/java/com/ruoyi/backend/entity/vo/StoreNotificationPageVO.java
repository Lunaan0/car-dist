package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@Schema(description = "门店端通知分页数据")
public class StoreNotificationPageVO {

    private Long total;
    private Long pages;
    private Integer current;
    private Integer size;
    private Long unreadCount;
    private List<StoreNotificationVO> records;
}
