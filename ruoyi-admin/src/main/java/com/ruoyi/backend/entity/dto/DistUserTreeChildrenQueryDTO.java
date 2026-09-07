package com.ruoyi.backend.entity.dto;

import lombok.Data;

/** 组织树直属子节点查询参数。占位节点通过区域字段定位，不把临时 ID 当作真实账号 ID。 */
@Data
public class DistUserTreeChildrenQueryDTO {

    private Long parentId;

    private Boolean placeholder;

    private String placeholderType;

    private String provinceName;

    private String cityName;

    private String districtName;
}
