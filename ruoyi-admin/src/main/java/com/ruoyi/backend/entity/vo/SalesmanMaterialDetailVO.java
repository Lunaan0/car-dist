package com.ruoyi.backend.entity.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 业务员查看素材详情所需的原始业务字段。
 *
 * <p>保存到相册、分享和生成海报均是客户端动作；接口不返回按钮名称、图标或布局配置。
 * “生成我的海报”尚未定义模板和个性化变量，因此本接口也不返回生成结果或占位数据。</p>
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
