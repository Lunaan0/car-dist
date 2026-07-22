package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import java.io.Serializable;

import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 推广素材表
 * </p>
 *
 * @author author
 * @since 2026-07-07
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_material")
public class DistMaterial extends BaseEntity {

    /**
     * 素材ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 素材标题
     */
    private String title;

    /**
     * 副标题/补充文案
     */
    private String subTitle;

    /**
     * 素材类型：poster海报/video短视频/article推广文章
     */
    private MaterialType materialType;

    /**
     * 分类名称，如新品上市/门店活动
     */
    private String categoryName;

    /**
     * 专题名称，用于App筛选
     */
    private String topicName;

    /**
     * 特质标签，多个以英文逗号分隔
     */
    private String featureTags;

    /**
     * 适用车型/车系，如理想L7
     */
    private String applicableModel;

    /**
     * 列表封面图URL
     */
    private String coverUrl;

    /**
     * 素材文件URL，海报原图/视频文件
     */
    private String contentUrl;

    /**
     * 推广文章正文/分享文案正文
     */
    private String contentText;

    /**
     * 分享标题
     */
    private String shareTitle;

    /**
     * 分享描述
     */
    private String shareDesc;

    /**
     * 总部统一推广话术
     */
    private String shareText;

    /**
     * 统一价格口径/报价说明
     */
    private String pricePolicy;

    /**
     * 合规提示/禁用说明
     */
    private String complianceNotice;

    /**
     * 海报宽度
     */
    private Integer posterWidth;

    /**
     * 海报高度
     */
    private Integer posterHeight;

    /**
     * 视频时长，单位秒
     */
    private Integer videoDuration;

    /**
     * 文件大小，单位字节
     */
    private Long fileSize;

    /**
     * 是否允许预览：0否 1是
     */
    private CommonPowerStatus allowPreview;

    /**
     * 是否允许保存：0否 1是
     */
    private CommonPowerStatus allowSave;

    /**
     * 是否允许分享：0否 1是
     */
    private CommonPowerStatus allowShare;

    /**
     * 历史“生成我的海报”开关。数据库列暂时保留以兼容存量记录，但该功能已下线，
     * 因此所有素材接口均不得序列化或接收此字段。
     */
    @JsonIgnore
    private CommonPowerStatus allowGenerate;

    /**
     * 审核状态：0待审核 1审核通过 2驳回
     */
    private String auditStatus;

    /**
     * 审核人
     */
    private String auditBy;

    /**
     * 审核时间
     */
    private LocalDateTime auditTime;

    /**
     * 审核备注
     */
    private String auditRemark;

    /**
     * 素材状态：0上架 1下架 2草稿
     */
    private String status;

    /**
     * 排序值，越小越靠前
     */
    private Integer sortOrder;

    /**
     * 上架开始时间
     */
    private LocalDateTime publishStartTime;

    /**
     * 上架结束时间
     */
    private LocalDateTime publishEndTime;

    /**
     * 上架人
     */
    private String publishedBy;

    /**
     * 上架时间
     */
    private LocalDateTime publishedTime;

    /**
     * 下架人
     */
    private String offlineBy;

    /**
     * 下架时间
     */
    private LocalDateTime offlineTime;

    /**
     * 下架原因
     */
    private String offlineReason;

}
