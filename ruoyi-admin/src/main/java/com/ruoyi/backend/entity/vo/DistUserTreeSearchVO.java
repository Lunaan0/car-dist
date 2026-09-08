package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 组织树搜索结果，nodes 为匹配节点及其上级路径组成的树。 */
@Data
public class DistUserTreeSearchVO {

    private String keyword;

    private Long total;

    private Boolean truncated;

    private List<DistUserTreeNodeVO> nodes = new ArrayList<>();
}
