package com.ruoyi.backend.entity.dto;

import lombok.Data;

/**
 * 业务员 App 推广素材查询条件。
 *
 * <p>素材由总部统一维护，不接受门店或业务员编号作为查询参数；数据范围始终由登录身份确定。
 * 专题和特质均直接对应 {@code dist_material} 中保存的原始字段，不承载页面展示文案。</p>
 */
@Data
public class SalesmanMaterialQueryDTO {

    private Integer pageNum;

    private Integer pageSize;

    /** 素材类型：poster、video、article。 */
    private String materialType;

    /** 专题名称。 */
    private String topicName;

    /** 兼容历史素材地址的分类筛选。 */
    private String categoryName;

    /** 兼容历史素材地址的适用车型筛选。 */
    private String applicableModel;

    /** 素材特质标签，按已保存的标签文本筛选。 */
    private String featureTag;

    /** 标题、分享标题或特质标签的关键字。 */
    private String keyword;
}
