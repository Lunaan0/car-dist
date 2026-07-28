package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.backend.enums.HomeContentType;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 车主首页运营内容。
 *
 * <p>广告、默认视频和使用手册共用封面及目标地址两个字段，App 根据 contentType 决定点击后的处理方式，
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

    /** OSS 公共桶对象键，只作为持久化标识，禁止保存代理地址或预签名地址。 */
    private String coverObjectKey;

    /** 仅广告类型使用的跳转地址。 */
    private String targetUrl;

    /** 视频或手册的 OSS 公共桶对象键。 */
    private String contentObjectKey;

    private Integer sortOrder;

    /** 0 启用，1 停用。 */
    private String status;
}
