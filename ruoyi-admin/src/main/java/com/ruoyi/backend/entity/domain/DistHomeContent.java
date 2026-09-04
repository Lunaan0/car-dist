package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.HomeContentType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 车主首页运营内容（广告、学习视频和使用手册）。广告媒体通过 mediaType 区分图片、视频和外部链接。
 *
 * <p>广告、学习视频和使用手册共用封面及媒体对象键，App 根据 contentType 和 mediaType 决定点击后的处理方式，
 * 避免后端拼接展示文案或绑定具体页面路由。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_home_content")
public class DistHomeContent extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String title;

    private HomeContentType contentType;

    /** 展示媒体标识：广告可为 image 图片、video 视频、link 外部广告；学习视频为 video，手册为 pdf。 */
    private String mediaType;

    /** OSS 公共桶对象键，只作为持久化标识，禁止保存代理地址或预签名地址。 */
    private String coverObjectKey;

    /** 仅广告且 mediaType=link（外部广告）时使用的跳转地址。 */
    private String targetUrl;

    /** 广告视频、学习视频或手册的 OSS 公共桶对象键；图片广告和外部广告为空。 */
    private String contentObjectKey;

    private Integer sortOrder;

    /** 0 启用，1 停用。 */
    private String status;
}
