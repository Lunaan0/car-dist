package com.ruoyi.backend.entity.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 业务员查看素材详情所需的原始业务字段。
 *
 * <p>预览、保存和分享均是客户端动作；接口仅返回对应的素材原始权限值，
 * 不返回按钮名称、图标或布局配置。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SalesmanMaterialDetailVO extends SalesmanMaterialListVO {

    private String subTitle;
    private String contentUrl;
    private String contentText;
    private Integer posterWidth;
    private Integer posterHeight;
    private Integer videoDuration;
    private Long fileSize;
    private String shareTitle;
    private String shareDesc;
    private String shareText;
    private String pricePolicy;
    private String complianceNotice;
}
