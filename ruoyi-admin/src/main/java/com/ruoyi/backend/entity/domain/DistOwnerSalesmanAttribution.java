package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 车主与负责业务员的长期归属关系。
 *
 * <p>推荐业务员形成永久归属；非推荐车主则记录最近一笔有效购车订单的业务员，
 * 后续新购车订单可以刷新该非永久归属。每笔业务订单仍会另行生成收益快照，
 * 本表只负责提供订单创建时的统一归属来源。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_owner_salesman_attribution")
public class DistOwnerSalesmanAttribution extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 车主 dist_user.id；数据库唯一约束保证一个车主只有一条当前归属。 */
    private Long ownerUserId;

    /** 负责业务员 dist_user.id。 */
    private Long salesmanUserId;

    /** 业务员当前对应门店；每笔订单创建时会重新按业务员资料校准。 */
    private Long storeId;

    /** salesman_referral、inherited_referral、latest_car_order 或 manual_assignment。 */
    private String sourceType;

    /** latest_car_order 来源的购车订单 ID；推荐来源为空。 */
    private Long sourceOrderId;

    /** latest_car_order 来源的购车订单编号；推荐来源为空。 */
    private String sourceOrderNo;

    /** 非永久归属对应购车订单的创建时间，用于并发刷新时进行新旧裁决。 */
    private LocalDateTime sourceOrderTime;

    /** true 表示推荐业务员永久绑定，不允许被后续购车订单覆盖。 */
    private Boolean permanent;

    private LocalDateTime boundTime;

    private LocalDateTime lastResolvedTime;
}
