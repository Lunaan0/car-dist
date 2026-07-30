package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;

/**
 * 购车订单创建、查询与交付服务费维护服务。
 *
 * <p>订单创建需在同一事务内完成价格快照、实车锁定和代理链路快照；订单详情按后台数据范围或 App 用户归属隔离。
 * 历史订单中的金额与归属信息均为下单时事实，不能由当前车型、库存或组织关系直接重算覆盖。</p>
 */
public interface IOrderService
{
    CarOrder createOrder(Long distUserId, CreateOrderDTO dto);

    IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO);

    IPage<OrderDetailVo> listAppOrders(Long distUserId, Integer pageNum, Integer pageSize);

    OrderDetailVo getDetail(Long id);

    OrderDetailVo getAppDetail(Long distUserId, Long id);

    /** 客户取消自己尚未交付的购车订单，并冲正该订单已预发的业务员提成。 */
    void cancelAppOrder(Long distUserId, Long id, String reason);

    /**
     * 将待领取订单绑定到当前后台账号及所属部门。
     */
    void claimOrder(Long id);

    void updateServiceFee(OrderServiceFeeUpdateDTO dto);

    /** 确认购车款到账，并将订单推进为可交付状态。 */
    void confirmPayment(OrderPaymentConfirmDTO dto);

    /**
     * 由已验明成功的支付渠道推进订单收款状态。
     *
     * <p>该方法不用于后台人工收款；调用方必须已在同一事务中将渠道流水从待支付原子更新为成功。</p>
     */
    void confirmPaymentByChannel(Long orderId, java.time.LocalDateTime paidTime);

    /** 由已成功的渠道退款撤销未交付订单的收款状态。 */
    void rollbackPaymentByChannel(Long orderId);

    /**
     * 支付渠道退款成功后取消未交付订单，并冲正该订单下单时冻结的业务员奖励。
     */
    void cancelOrderAfterRefundByChannel(Long orderId, String reason);

    /** 确认实车实际交付，并按订单快照启用质保。 */
    void confirmDelivery(Long id, OrderDeliveryConfirmDTO dto);
}
