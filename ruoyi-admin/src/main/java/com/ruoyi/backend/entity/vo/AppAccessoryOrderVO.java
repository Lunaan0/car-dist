package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * App 配件订单原始数据视图。
 *
 * <p>订单状态、金额和商品快照保持数据库原始值，状态文案及商品名称拼接由前端负责。</p>
 */
@Data
@Schema(description = "App 配件订单")
public class AppAccessoryOrderVO {

    private Long id;
    private String orderNo;
    private Integer orderStatus;
    private Integer payType;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    private Date createTime;
    private List<DistAccessoryOrderItem> items = Collections.emptyList();
}
