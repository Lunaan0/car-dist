package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

/**
 * 营销素材录入页可选择字段的候选项。
 *
 * <p>适用车型来自启用的车型主数据，分类由管理端使用固定业务选项。</p>
 */
@Data
public class DistMaterialFormOptionsVO {

    private List<String> applicableModels;
}
