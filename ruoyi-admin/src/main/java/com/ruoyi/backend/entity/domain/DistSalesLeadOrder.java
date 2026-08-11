package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 线索与订单的关系记录；同一订单只能归属于一条同类型线索。 */
@Data
@TableName("dist_sales_lead_order")
public class DistSalesLeadOrder {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long leadId;
    private String orderType;
    private Long orderId;
    private LocalDateTime createTime;
}
