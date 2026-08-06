package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;

import java.util.List;

/**
 * 购车订单创建、查询与交付服务费维护服务。
 *
 * <p>订单创建需在同一事务内完成价格快照、实车锁定和代理链路快照；订单详情按后台数据范围或 App 用户归属隔离。
 * 历史订单中的金额与归属信息均为下单时事实，不能由当前车型、库存或组织关系直接重算覆盖。</p>
 */
public interface IOrderService
{
    OrderDetailVo createOrder(Long distUserId, CreateOrderDTO dto);

    IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO);

    IPage<OrderDetailVo> listAppOrders(Long distUserId, Integer pageNum, Integer pageSize);

    OrderDetailVo getDetail(Long id);

    OrderDetailVo getAppDetail(Long distUserId, Long id);

    /** 供跨部门子资源复用订单数据范围校验，防止仅凭子资源 ID 绕过订单权限。 */
    void assertAdminOrderAccessible(Long id);

    /** 客户取消自己尚未交付的购车订单，并冲正该订单已预发的业务员提成。 */
    void cancelAppOrder(Long distUserId, Long id, String reason);

    /**
     * 将待领取订单绑定到当前后台账号及所属部门。
     */
    void claimOrder(Long id);

    void updateServiceFee(OrderServiceFeeUpdateDTO dto);

    /** 后台按部门登记购置税、保险和上牌服务费实额。 */
    void updateActualFees(OrderActualFeeUpdateDTO dto);

    /** 由购车人本人确认最终落地费用和应补差额。 */
    void confirmActualFees(Long ownerUserId, Long orderId);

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

    /** 合同、款项和部门前置条件满足后，由订单经办人锁定一台实车。 */
    void allocateVehicle(Long id);

    /** 确认实车实际交付，并按订单快照启用质保。 */
    void confirmDelivery(Long id, OrderDeliveryConfirmDTO dto);

    /** 查询当前订单所属门店中可作为交车人的员工选项。*/
    List<OrderDeliveryEmployeeOptionVO> listDeliveryEmployeeOptions(Long id);
}
