package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 汽车配套礼品库。
 *
 * <p>礼品是独立于配件商城和车辆销售套餐的后台基础资料，不参与库存、订单金额、
 * 支付或佣金计算。订单选用礼品时会复制快照，礼品库后续调整不会覆盖历史事实。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("car_gift")
public class CarGift extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String giftName;

    private String categoryName;

    private String imageObjectKey;

    /** 由服务层按当前对象存储配置生成，仅作为历史 API 图片展示字段返回。 */
    @TableField(exist = false)
    private String imageUrl;

    private String specification;

    private String unit;

    /** 后台参考价，单位为分；不进入购车订单金额。 */
    private Long referencePriceCents;

    /** enabled-启用，disabled-停用。 */
    private String status;

    private Integer sortOrder;
}
