package com.ruoyi.backend.entity.vo;

import lombok.Data;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/** 后台服务订单中心的统一行数据，保留各业务订单的原始状态编码。 */
@Data
public class ServiceOrderVO {
    private Long id;
    private String orderType;
    private String orderNo;
    private Long userId;
    private String orderStatus;
    private String payStatus;
    private BigDecimal totalAmount;
    private Date createTime;
    private String contactName;
    private String contactPhone;
    private String summary;
    /** 配件订单安装方式快照；非配件订单为空。 */
    private String installationMethod;
    /** 配件订单配送方式快照；非配件订单为空。 */
    private String deliveryMethod;
    /** 取消订单时保留的业务原因；仅详情页展示。 */
    private String cancelReason;
    /** 配件订单的下单商品快照；列表接口不填充，避免分页查询产生额外明细查询。 */
    private List<ServiceOrderItemVO> accessoryItems;
}
