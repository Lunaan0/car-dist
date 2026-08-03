package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDate;

/**
 * 推广入口行为流水。微信不会提供朋友圈浏览数据，本表只记录进入本系统后可确认的扫码、访问和绑定行为。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_saleman_promotion_event")
public class DistPromotionEvent extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long promotionLinkId;

    /** scan/visit/bind，统计时同一用户同类行为只取一次，匿名扫码按流水计数。 */
    private String eventType;

    /** 已登录或注册完成后的访问用户；匿名扫码时为空。 */
    private Long visitorUserId;

    /**
     * 事件归因日期。访问事件按自然日去重；绑定事件记录真实日期，并由
     * uk_promotion_bind_once_per_link 唯一索引保证一个用户对一个入口最多只归因一次。
     */
    private LocalDate eventDate;
}
