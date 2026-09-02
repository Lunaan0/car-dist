package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 财务确认的利润组成事实；金额统一使用分，展示格式由前端负责。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("dist_profit_item")
public class DistProfitItem extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String idempotencyKey;
    private Long carOrderId;
    private Long vehicleId;
    private String category;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long revenueCents;
    private Long costCents;

    /** 经营税费（分），只扣经营利润，不包含受益人个人代扣税。 */
    private Long businessTaxCents;

    /** 该利润项对应的佣金及分红支出快照（分）。 */
    private Long commissionExpenseCents;

    /** 代收代付金额（分），如购置税；收入与实际缴纳成本应同时记录。 */
    private Long passThroughCents;

    private Long marginBaseCents;
    private String entryMode;
    private String itemStatus;
    private LocalDateTime occurredTime;
    private String confirmedBy;
    private LocalDateTime confirmedTime;
    private String reversalReason;
    private String reversedBy;
    private LocalDateTime reversedTime;
}
