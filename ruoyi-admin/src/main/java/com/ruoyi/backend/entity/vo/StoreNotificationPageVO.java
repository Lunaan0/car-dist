package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
@Schema(description = "门店端通知分页数据")
public class StoreNotificationPageVO {

    private Long total;
    private Long pages;
    private Integer current;
    private Integer size;
    private Long unreadCount;
    /** 各门店通知分类的全量记录数，避免前端仅用当前分页数据错误隐藏分类入口。 */
    private Map<String, Long> categoryTotals;
    /** 各门店通知分类的全量未读数，用于全部页的分类角标。 */
    private Map<String, Long> categoryUnreadCounts;
    private List<StoreNotificationVO> records;
}
