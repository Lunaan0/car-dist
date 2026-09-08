package com.ruoyi.backend.entity.vo;

import lombok.Data;

/** 组织树直属下级批量统计结果。 */
@Data
public class DistUserTreeChildCountVO {

    private Long parentId;

    private Integer childCount;
}
