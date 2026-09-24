package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.CreateOrderDTO;
import com.ruoyi.server.entity.dto.OrderPageDTO;
import com.ruoyi.server.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.server.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.server.entity.dto.OrderActualFeeUpdateDTO;
import com.ruoyi.server.entity.dto.OrderDepositAmountUpdateDTO;
import com.ruoyi.server.entity.dto.OrderFinalFeeSaveDTO;
import com.ruoyi.server.entity.dto.OrderCostSnapshotSaveDTO;
import com.ruoyi.server.entity.dto.OrderContractFeeQuoteDTO;
import com.ruoyi.server.entity.vo.OrderDetailVo;
import com.ruoyi.server.entity.vo.OrderCostSnapshotVO;
import com.ruoyi.server.entity.vo.OrderDeliveryEmployeeOptionVO;
import com.ruoyi.server.entity.vo.OrderManagePageVo;

import java.util.List;

/**
 * 购车订单创建、查询与交付服务费维护服务。
 *
 * <p>订单创建需在同一事务内完成价格与业务归属快照，但不提前占用具体实车；合同和定金条件满足后再从
 * 全国同配置同颜色库存中配车。订单详情按后台数据范围或 App 用户归属隔离，历史金额与归属不能重算覆盖。</p>
 */
public interface IOrderService
{
    OrderDetailVo createOrder(Long distUserId, CreateOrderDTO dto);

    IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO);

    /** 隐藏已完成或已取消的购车订单，仅影响后台订单中心。 */
    void hideAdminOrder(Long id);

    /** 恢复已隐藏的购车订单在后台订单中心显示。 */
    void restoreAdminOrder(Long id);

    IPage<OrderDetailVo> listAppOrders(Long distUserId, Integer pageNum, Integer pageSize);

    OrderDetailVo getDetail(Long id);

    OrderDetailVo getAppDetail(Long distUserId, Long id);

    /** 供跨部门子资源复用订单数据范围校验，防止仅凭子资源 ID 绕过订单权限。 */
    void assertAdminOrderAccessible(Long id);

    /**
     * 按当前子资源实际权限校验订单数据范围。
     * 礼品等跨部门子资源不能使用账号所有角色的最宽订单范围，避免无关的“全部数据”角色放大权限。
     */
    void assertAdminOrderAccessible(Long id, String requiredPermission);

    /** 客户取消自己尚未交付的购车订单，并冲正该订单已预发的业务员提成。 */
    void cancelAppOrder(Long distUserId, Long id, String reason);

    /** 后台取消尚未确认定金、且尚未绑定实车的购车订单；只取消订单，不释放车辆或退款。 */
    void cancelBeforeDepositConfirmation(Long orderId, String reason);

    /** 后台退回已支付定金并取消未交付购车订单；如订单已占用实车，同时释放该订单的车辆占用。 */
    void refundDepositAndCancel(Long orderId, String reason);

    /**
     * 将待领取订单绑定到当前后台账号及所属部门。
     */
    void claimOrder(Long id);

    /** 新订单在领取时原子设置签约报价；旧订单仍可使用无报价领取。 */
    void claimOrder(Long id, OrderContractFeeQuoteDTO quote);

    /** 车主确认签约报价的当前版本，之后才允许生成或签署购车合同。 */
    void confirmContractFees(Long ownerUserId, Long orderId, Long expectedRevision);

    void updateServiceFee(OrderServiceFeeUpdateDTO dto);

    /** 后台按部门登记购置税、保险和上牌服务费实额。 */
    void updateActualFees(OrderActualFeeUpdateDTO dto);

    /** 后台保存五项客户费用及独立的员工交付费，金额单位均为分。 */
    OrderDetailVo saveFinalFees(Long id, OrderFinalFeeSaveDTO dto);

    /** 后台原子保存并确认五项客户应付费用，确认后等待车主本人确认。 */
    OrderDetailVo confirmFinalFees(Long id, OrderFinalFeeSaveDTO dto);

    /** 支付、交付或取消前，后台以费用版本保护订单五项直接成本快照。 */
    OrderCostSnapshotVO saveCostSnapshot(Long id, OrderCostSnapshotSaveDTO dto);

    /** 后台确认或调整未支付的新车订单定金，金额单位为分。 */
    void updateDepositAmount(OrderDepositAmountUpdateDTO dto);

    /** 门店 App 确认订单定金；身份和门店范围由调用方传入并在服务内复核。 */
    void updateDepositAmountForStore(Long storeUserId, OrderDepositAmountUpdateDTO dto);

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

    /**
     * 后台释放未交付订单的车辆预占或锁定；已付定金订单由实现先完成退款。
     * 购车合同一旦签署，必须走合同终止/退款审批流程，不能调用普通释放入口。
     */
    void releaseVehicleReservation(Long id, String reason);

    /** 确认实车实际交付，并按订单快照启用质保。 */
    void confirmDelivery(Long id, OrderDeliveryConfirmDTO dto);

    /**
     * 客户确认已顺利提车后完成订单交付收口。
     *
     * <p>该方法不暴露给后台控制器。调用方必须先完成客户身份和交付档案状态校验，
     * 防止门店单方登记交车资料后直接写入正式交付事实。</p>
     */
    void completeDeliveryAfterOwnerConfirmation(Long id, java.time.LocalDateTime deliveredTime,
                                                Long deliveryEmployeeUserId);

    /** 查询当前订单所属门店中可作为交车人的员工选项。*/
    List<OrderDeliveryEmployeeOptionVO> listDeliveryEmployeeOptions(Long id);
}
