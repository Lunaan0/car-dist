package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 购车订单配套礼品记录。
 *
 * <p>名称、图片、规格、单位和参考价均为登记时快照。记录仅描述订单获赠及实际发放事实，
 * 不与配件库存、购车支付或财务结算建立联动。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_order_gift")
public class CarOrderGift extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long giftId;

    private String giftNameSnapshot;

    private String giftImageObjectKeySnapshot;

    private String specificationSnapshot;

    private String unitSnapshot;

    /** 登记时的后台参考价快照，单位为分，不向车主端返回。 */
    private Long referencePriceCentsSnapshot;

    private Integer quantity;

    /** pending-待发放，issued-已发放。 */
    private String issueStatus;

    private LocalDateTime issuedTime;

    private Long issuedBySysUserId;

    private String issuedByName;
}
