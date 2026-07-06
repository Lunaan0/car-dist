package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DistPermissionMenuTreeNodeVO {

    private Long id;

    private Long parentId;

    private String label;

    private String menuType;

    private String perms;

    private List<DistPermissionMenuTreeNodeVO> children = new ArrayList<>();
}
