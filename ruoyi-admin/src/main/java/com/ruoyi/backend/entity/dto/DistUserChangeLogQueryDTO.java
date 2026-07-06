package com.ruoyi.backend.entity.dto;

import lombok.Data;

@Data
public class DistUserChangeLogQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    private Long userId;

    private Long treeNodeId;

    private String keyword;

    private String changeType;
}
