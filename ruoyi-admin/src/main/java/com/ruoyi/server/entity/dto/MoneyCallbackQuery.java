package com.ruoyi.server.entity.dto;

import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

/** 回调运维按限定时间段分页查询，字段只用于参数化条件。 */
@Getter
@Setter
public class MoneyCallbackQuery {
    private Integer pageNum;
    private Integer pageSize;
    private String provider;
    private String notificationKind;
    private String channelProfileId;
    private String status;
    private String targetNo;
    private Long eventId;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) private LocalDateTime from;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) private LocalDateTime to;
}
