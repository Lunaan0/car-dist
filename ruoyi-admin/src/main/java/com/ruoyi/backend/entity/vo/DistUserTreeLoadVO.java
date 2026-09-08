package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 组织树入口响应，按数据量选择完整树或懒加载树。 */
@Data
public class DistUserTreeLoadVO {

    private String mode;

    private Integer threshold;

    private Long totalCount;

    private List<Long> expandedNodeIds = new ArrayList<>();

    private List<DistUserTreeNodeVO> nodes = new ArrayList<>();
}
