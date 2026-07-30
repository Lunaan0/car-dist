package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 微信小程序流量主广告位配置。
 *
 * <p>该表只保存微信官方广告组件所需的广告单元信息，不能存放自营推广图、跳转链接或点击统计，
 * 自营运营内容仍由 {@code dist_home_content} 独立维护，避免两种广告的归因和平台规则混在一起。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_wechat_ad_slot")
public class DistWechatAdSlot extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 业务代码，例如 HOME_BANNER；同一代码在全系统唯一。 */
    private String slotCode;

    /** 管理端展示名称。 */
    private String slotName;

    /** 对应的小程序页面代码，例如 owner_home。 */
    private String pageCode;

    /** 微信组件类型：ad 或 ad-custom。 */
    private String componentType;

    /** 微信公众平台为当前 AppID 分配的广告单元 ID。 */
    private String unitId;

    /** 普通 ad 组件的广告样式：banner、video、grid；ad-custom 不使用此字段。 */
    private String adType;

    /** 自动刷新秒数；为空时交给微信组件采用默认行为。 */
    private Integer adIntervals;

    /** 0 启用，1 停用。 */
    private String status;

    /** 小程序最近一次上报的组件运行状态：LOAD 或 ERROR。 */
    private String lastRuntimeStatus;

    /** 微信组件最近一次错误码；加载成功时清空。 */
    private String lastErrorCode;

    /** 微信组件最近一次错误信息；仅用于运营排查，不记录用户信息。 */
    private String lastErrorMessage;

    /** 最近一次小程序运行状态上报时间。 */
    private java.time.LocalDateTime lastRuntimeTime;
}
