package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/** 素材表中可用于筛选的原始专题和特质字段。 */
@Data
public class SalesmanMaterialFilterVO {

    private List<String> topicNames;
    private List<String> featureTags;
}
