package com.ruoyi.server.entity.dto;

import lombok.Data;

/** 组织树远程搜索参数。 */
@Data
public class DistUserTreeSearchQueryDTO {

    private String keyword;

    private Integer pageNum = 1;

    private Integer pageSize = 50;
}
