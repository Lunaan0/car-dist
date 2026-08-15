package com.ruoyi.backend.entity.vo;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SysBusinessNoticePageVO {
    private long total;
    private long pages;
    private int current;
    private int size;
    private long unreadCount;
    private long pendingCount;
    private long overdueCount;
    private List<SysBusinessNoticeVO> records;
}
