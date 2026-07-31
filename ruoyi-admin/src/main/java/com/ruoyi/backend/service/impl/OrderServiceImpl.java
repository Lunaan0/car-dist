package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderPaymentConfirmDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.dto.OrderDeliveryConfirmDTO;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.DeliveryOwnerPreviewVO;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.CarVehicleInventoryStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.SettlementStatus;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.system.mapper.SysDeptMapper;
import com.ruoyi.common.core.domain.entity.SysDept;
import com.ruoyi.backend.service.DepartmentTaskScopePolicy;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.DistAgentSnapshotService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IOrderService;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.backend.service.SalesLeadService;
import com.ruoyi.backend.service.OrderPrepaidCommissionService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService
{
    private static final String PAYMENT_TYPE_FULL = "full";
    private static final String PAYMENT_TYPE_LOAN = "loan";

    private final DistOrderMapper distOrderMapper;
    private final SysDeptMapper sysDeptMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final CarVariantMapper carVariantMapper;
    private final PriceCalculateService priceCalculateService;
    private final ICarSalePackageService carSalePackageService;
    private final IDistUserService distUserService;
    private final DistAgentSnapshotService distAgentSnapshotService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final SalesLeadService salesLeadService;
    private final OrderPrepaidCommissionService orderPrepaidCommissionService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderDetailVo createOrder(Long distUserId, CreateOrderDTO dto)
    {
        if (distUserId == null) {
            throw new ServiceException("当前用户未登录");
        }
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            throw new ServiceException("当前用户不存在");
        }

        String paymentType = resolvePaymentType(dto);
        validatePaymentParams(dto, paymentType);
        CalculatePriceVo priceVo = buildPriceVo(dto, paymentType);
        Long customerUserId = resolveCustomerUserId(distUserId, currentUser);

        CarOrder order = new CarOrder();
        order.setOrderNo(generateOrderNo());
        order.setUserId(distUserId);
        order.setCustomerUserId(customerUserId);
        order.setReferrerUserId(currentUser.getReferrerId());
        order.setStoreId(dto.getStoreId());
        order.setOrderType("new_car");
        order.setPaymentType(PaymentType.fromValue(paymentType));
        order.setOrderStatus(CarOrderStatus.PENDING);
        order.setCommissionStatus(SettlementStatus.UNSETTLED);
        order.setServiceFee(0L);
        order.setServiceFeeStatus(SettlementStatus.UNSETTLED);
        order.setTotalAmount(priceVo.getCarPriceCents());
        order.setCreateBy(resolveCreateBy(currentUser));

        int rows = distOrderMapper.insert(order);
        if (rows != 1) {
            throw new ServiceException("创建订单失败");
        }

        CarVehicle lockedVehicle = lockAvailableVehicle(dto, order.getId());
        CarVariant selectedVariant = carVariantMapper.selectById(dto.getVariantId());
        if (selectedVariant == null) {
            throw new ServiceException("所选车型配置不存在");
        }
        CarSalePackage selectedPackage = dto.getPackageId() == null ? null
            : carSalePackageService.getAvailablePackage(dto.getPackageId(), dto.getVariantId());

        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(order.getId());
        info.setVariantId(dto.getVariantId());
        info.setPackageId(selectedPackage == null ? null : selectedPackage.getId());
        info.setPackageName(selectedPackage == null ? null : selectedPackage.getPackageName());
        info.setPackageAdjustmentCents(selectedPackage == null ? 0L : selectedPackage.getPriceAdjustmentCents());
        info.setPackageContent(selectedPackage == null ? null : selectedPackage.getPackageContent());
        info.setVehicleId(lockedVehicle.getId());
        info.setVin(lockedVehicle.getVin());
        info.setVehicleColor(lockedVehicle.getVehicleColor());
        // 质保规则在下单时固化到订单车辆档案，避免后续车型配置调整影响已售车辆。
        info.setWarrantyYears(selectedVariant.getWarrantyYears());
        info.setWarrantyScope(selectedVariant.getWarrantyScope());
        info.setDownPaymentRatio(priceVo.getDownPaymentRatio());
        info.setLoanYears(priceVo.getLoanYears());
        info.setCarPriceCents(priceVo.getCarPriceCents());
        info.setDownPaymentCents(priceVo.getDownPaymentCents());
        // 算价返回已精简，不再单独返回贷款额，订单落库时按车价减首付现算。
        info.setLoanAmountCents(Math.max(0L, priceVo.getCarPriceCents() - priceVo.getDownPaymentCents()));
        info.setMonthlyPaymentCents(priceVo.getMonthlyPaymentCents());
        info.setTotalCents(priceVo.getTotalLandingCents());

        rows = carOrderInfoMapper.insert(info);
        if (rows != 1) {
            throw new ServiceException("保存算价信息失败");
        }

        List<DistUser> chain = distUserService.traceUpline(customerUserId);
        distAgentSnapshotService.createSnapshot(order.getId(), customerUserId, chain);
        // 业务员下单提成以创建订单时的代理链为准，避免后续调岗或上级关系调整改变受益人。
        orderPrepaidCommissionService.creditSalesmanPrepaidCommission(order, chain);
        // 订单和线索在同一事务中同步，确保业务员看到已下单客户时必然能追溯到真实订单。
        salesLeadService.syncOrderedLead(order, currentUser);

        // 订单和订单快照均在当前事务内刚完成持久化，直接组装白名单响应，避免控制器再次回查实体后再转换。
        return buildOrderDetailVo(order, info);
    }

    private CarVehicle lockAvailableVehicle(CreateOrderDTO dto, Long orderId) {
        CarVehicle vehicle = carVehicleMapper.selectFirstAvailableForUpdate(
            dto.getVariantId(),
            dto.getStoreId(),
            dto.getVehicleColor().trim()
        );
        if (vehicle == null) {
            throw new ServiceException("所选门店当前没有该颜色的可售车辆，请重新选择颜色或提车门店");
        }

        vehicle.setInventoryStatus(CarVehicleInventoryStatus.LOCKED);
        vehicle.setLockedOrderId(orderId);
        vehicle.setLockedTime(LocalDateTime.now());
        int rows = carVehicleMapper.updateById(vehicle);
        if (rows != 1) {
            throw new ServiceException("锁定车辆失败，请稍后重试");
        }
        return vehicle;
    }

    @Override
    public IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO)
    {
        int pageNum = PageUtils.normalizePageNum(pageDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100);
        Page<OrderManagePageVo> page = new Page<>(pageNum, pageSize);
        DepartmentTaskScopePolicy.Scope departmentScope = resolveDepartmentScope();
        IPage<OrderManagePageVo> result = distOrderMapper.selectPageWithCustomer(
            page, pageDTO, null, null, departmentScope);
        for (OrderManagePageVo record : result.getRecords()) {
            fillDeliveryOwnerPreview(record);
        }
        return result;
    }

    @Override
    public IPage<OrderDetailVo> listAppOrders(Long distUserId, Integer pageNum, Integer pageSize) {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        int resolvedPageNum = PageUtils.normalizePageNum(pageNum);
        int resolvedPageSize = PageUtils.normalizePageSize(pageSize, 10, 50);
        Page<CarOrder> page = new Page<>(resolvedPageNum, resolvedPageSize);
        IPage<CarOrder> orderPage = distOrderMapper.selectPage(page, new LambdaQueryWrapper<CarOrder>()
            .and(wrapper -> wrapper.eq(CarOrder::getUserId, distUserId)
                .or()
                .eq(CarOrder::getCustomerUserId, distUserId))
            .orderByDesc(CarOrder::getCreateTime));

        Page<OrderDetailVo> result = new Page<>(orderPage.getCurrent(), orderPage.getSize(), orderPage.getTotal());
        result.setRecords(orderPage.getRecords().stream().map(this::buildOrderDetailVo).collect(Collectors.toList()));
        return result;
    }

    @Override
    public OrderDetailVo getDetail(Long id)
    {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }

        assertOrderAccessible(order);
        return buildOrderDetailVo(order);
    }

    @Override
    public OrderDetailVo getAppDetail(Long distUserId, Long id)
    {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (!Objects.equals(order.getUserId(), distUserId) && !Objects.equals(order.getCustomerUserId(), distUserId)) {
            throw new ServiceException("无权访问当前订单数据");
        }
        return buildOrderDetailVo(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelAppOrder(Long distUserId, Long id, String reason) {
        if (distUserId == null) {
            throw new ServiceException("请先登录");
        }
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null || (!Objects.equals(order.getUserId(), distUserId)
            && !Objects.equals(order.getCustomerUserId(), distUserId))) {
            throw new ServiceException("订单不存在或无权取消");
        }
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("车辆已交付，不能取消订单");
        }
        if (order.getOrderPaidTime() != null) {
            // 已付款订单必须先走支付退款，不能用取消接口绕过客户款项的退款流水。
            throw new ServiceException("订单已付款，请先完成退款后再取消订单");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            throw new ServiceException("取消原因不能为空");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            return;
        }
        if (!CarOrderStatus.PENDING.equals(order.getOrderStatus())) {
            throw new ServiceException("当前订单状态不支持客户取消");
        }

        int updated = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 订单状态是取消与提成冲正的并发裁决点，保证同一订单只执行一次资金回退。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getOrderStatus, order.getOrderStatus())
            .isNull(CarOrder::getDeliveredTime)
            .isNull(CarOrder::getOrderPaidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getCancelledTime, LocalDateTime.now())
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, "app-cancel"));
        if (updated != 1) {
            throw new ServiceException("订单状态已变化，不能取消");
        }
        releaseLockedVehicle(order.getId());
        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(order.getId(), normalizedReason, "app-cancel");
    }

    /** 订单取消后仅释放仍由该订单锁定的实车，避免误改后续订单已重新锁定的库存。 */
    private void releaseLockedVehicle(Long orderId) {
        carVehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getLockedOrderId, orderId)
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.LOCKED)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.AVAILABLE)
            .set(CarVehicle::getLockedOrderId, null)
            .set(CarVehicle::getLockedTime, null)
            .set(CarVehicle::getUpdateBy, "app-cancel"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void claimOrder(Long id) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        DepartmentTaskScopePolicy.Scope scope = resolveDepartmentScope();
        Long currentUserId = SecurityUtils.getUserId();
        if (order.getHandlerSysUserId() != null && !Objects.equals(order.getHandlerSysUserId(), currentUserId)) {
            throw new ServiceException("订单已被其他后台人员领取");
        }
        if (order.getHandlerSysUserId() == null) {
            assertUnassignedOrderClaimable(scope);
            if (distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
                .eq(CarOrder::getId, order.getId())
                .isNull(CarOrder::getHandlerSysUserId)
                .set(CarOrder::getHandlerSysUserId, currentUserId)
                .set(CarOrder::getHandlerDeptId, SecurityUtils.getDeptId())
                .set(CarOrder::getUpdateBy, SecurityUtils.getUsername())) != 1) {
                throw new ServiceException("订单已被其他后台人员领取，请刷新后重试");
            }
        } else {
            assertOrderAccessible(order);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateServiceFee(OrderServiceFeeUpdateDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        SettlementStatus settlementStatus = SettlementStatus.fromCode(dto.getServiceFeeStatus());
        if (settlementStatus == null) {
            throw new ServiceException("交付服务费结算状态不合法");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 服务费可能由多个后台操作员维护；以读取时的金额和结算状态作为比较条件，避免后到请求覆盖先到请求。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getServiceFee, order.getServiceFee())
            .eq(CarOrder::getServiceFeeStatus, order.getServiceFeeStatus())
            .set(CarOrder::getServiceFee, dto.getServiceFee())
            .set(CarOrder::getServiceFeeStatus, settlementStatus)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (rows != 1) {
            throw new ServiceException("订单服务费已被其他操作更新，请刷新后重试");
        }
    }

    /**
     * 确认车辆实际交付，并在同一事务中启用订单质保。
     *
     * <p>质保不能以订单创建日或付款日替代交付日。本方法同时更新订单、实车和订单
     * 车辆快照，保证 VIN 对应车辆的交付状态与质保起算日期一致。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPayment(OrderPaymentConfirmDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertCurrentHandler(order);
        if (order.getDeliveredTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("当前订单不能确认收款");
        }
        if (order.getOrderPaidTime() != null) {
            throw new ServiceException("订单已确认收款，不能重复操作");
        }
        LocalDateTime paidTime = dto.getPaidTime() == null ? LocalDateTime.now() : dto.getPaidTime();
        if (paidTime.isAfter(LocalDateTime.now()) || (order.getCreateTime() != null
            && paidTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() < order.getCreateTime().getTime())) {
            throw new ServiceException("收款时间必须在订单创建后且不能晚于当前时间");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 仅允许未收款、未取消且未交付的快照完成收款，数据库条件是并发场景下的最终裁决。
            .eq(CarOrder::getId, order.getId())
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getOrderPaidTime, paidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认收款，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPaymentByChannel(Long orderId, LocalDateTime paidTime) {
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        if (paidTime == null || paidTime.isAfter(LocalDateTime.now())) {
            throw new ServiceException("支付成功时间不合法");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 渠道回执可能重复到达，条件更新确保只有首个成功回执能够推进订单。
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getOrderPaidTime, paidTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getUpdateBy, "payment-channel"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认渠道收款");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rollbackPaymentByChannel(Long orderId) {
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 退款不能撤销已经交付的订单，防止将已进入售后链路的车辆重新置为待处理。
            .eq(CarOrder::getId, orderId)
            .isNull(CarOrder::getDeliveredTime)
            .isNotNull(CarOrder::getOrderPaidTime)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .set(CarOrder::getOrderPaidTime, null)
            .set(CarOrder::getOrderStatus, CarOrderStatus.PENDING)
            .set(CarOrder::getUpdateBy, "payment-refund"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能撤销渠道收款");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrderAfterRefundByChannel(Long orderId, String reason) {
        String normalizedReason = reason == null ? null : reason.trim();
        if (!StringUtils.hasText(normalizedReason)) {
            normalizedReason = "购车款退款";
        }
        CarOrder order = distOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 退款与取消在同一状态迁移中完成，避免订单回到待处理后遗留可结算奖励。
            .eq(CarOrder::getId, orderId)
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNotNull(CarOrder::getOrderPaidTime)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getOrderPaidTime, null)
            .set(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
            .set(CarOrder::getCancelledTime, LocalDateTime.now())
            .set(CarOrder::getRemark, normalizedReason)
            .set(CarOrder::getUpdateBy, "payment-refund"));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能完成退款取消");
        }
        releaseLockedVehicle(orderId);
        orderPrepaidCommissionService.reverseSalesmanPrepaidCommission(orderId, normalizedReason, "payment-refund");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmDelivery(Long id, OrderDeliveryConfirmDTO dto) {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        assertCurrentHandler(order);
        if (order.getDeliveredTime() != null) {
            throw new ServiceException("订单已确认交付，不能重复操作");
        }
        if (order.getOrderPaidTime() == null || !CarOrderStatus.PROCESSING.equals(order.getOrderStatus())) {
            throw new ServiceException("订单须先确认收款并处于处理中，才能确认交付");
        }

        CarOrderInfo info = carOrderInfoMapper.selectById(id);
        if (info == null || info.getVehicleId() == null) {
            throw new ServiceException("订单尚未关联实车，不能确认交付");
        }
        CarVehicle vehicle = carVehicleMapper.selectById(info.getVehicleId());
        if (vehicle == null || !Objects.equals(vehicle.getLockedOrderId(), order.getId())
            || vehicle.getInventoryStatus() != CarVehicleInventoryStatus.LOCKED) {
            throw new ServiceException("订单关联实车状态异常，不能确认交付");
        }

        LocalDateTime deliveredTime = dto.getDeliveredTime();
        if (deliveredTime.isAfter(LocalDateTime.now()) || deliveredTime.isBefore(order.getOrderPaidTime())) {
            throw new ServiceException("实际交付时间必须在收款时间之后且不能晚于当前时间");
        }
        LocalDate warrantyStartDate = deliveredTime.toLocalDate();
        int rows = distOrderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            // 交付必须基于刚才校验过的“已收款 + 处理中”快照；条件不成立说明订单已被取消或由其他请求处理。
            .eq(CarOrder::getId, order.getId())
            .eq(CarOrder::getOrderPaidTime, order.getOrderPaidTime())
            .eq(CarOrder::getOrderStatus, CarOrderStatus.PROCESSING)
            .isNull(CarOrder::getDeliveredTime)
            .set(CarOrder::getDeliveredTime, deliveredTime)
            .set(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .set(CarOrder::getUpdateBy, SecurityUtils.getUsername()));
        if (rows != 1) {
            throw new ServiceException("订单状态已变化，不能确认交付，请刷新后重试");
        }

        if (carVehicleMapper.update(null, new LambdaUpdateWrapper<CarVehicle>()
            .eq(CarVehicle::getId, vehicle.getId())
            .eq(CarVehicle::getLockedOrderId, order.getId())
            .eq(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.LOCKED)
            .set(CarVehicle::getInventoryStatus, CarVehicleInventoryStatus.DELIVERED)
            .set(CarVehicle::getDeliveredTime, deliveredTime)
            .set(CarVehicle::getUpdateBy, SecurityUtils.getUsername())) != 1) {
            throw new ServiceException("实车状态已变化，不能确认交付");
        }

        LocalDate warrantyEndDate = info.getWarrantyYears() != null && info.getWarrantyYears() > 0
            ? warrantyStartDate.plusYears(info.getWarrantyYears()) : null;
        if (carOrderInfoMapper.update(null, new LambdaUpdateWrapper<CarOrderInfo>()
            .eq(CarOrderInfo::getOrderId, info.getOrderId())
            .eq(CarOrderInfo::getVehicleId, vehicle.getId())
            .set(CarOrderInfo::getWarrantyStartDate, warrantyStartDate)
            .set(CarOrderInfo::getWarrantyEndDate, warrantyEndDate)) != 1) {
            throw new ServiceException("写入订单质保信息失败");
        }
        orderPrepaidCommissionService.releaseSalesmanPrepaidCommission(order.getId(), SecurityUtils.getUsername());
    }

    private String resolvePaymentType(CreateOrderDTO dto) {
        if (StringUtils.hasText(dto.getPaymentType())) {
            String paymentType = dto.getPaymentType().trim().toLowerCase();
            if (PAYMENT_TYPE_FULL.equals(paymentType) || PAYMENT_TYPE_LOAN.equals(paymentType)) {
                return paymentType;
            }
            throw new ServiceException("付款方式仅支持 full 或 loan");
        }

        boolean downPaymentEmpty = dto.getDownPaymentRatio() == null || dto.getDownPaymentRatio() == 0;
        boolean loanYearsEmpty = dto.getLoanYears() == null || dto.getLoanYears() == 0;
        if (downPaymentEmpty && loanYearsEmpty) {
            return PAYMENT_TYPE_FULL;
        }
        if (!downPaymentEmpty && !loanYearsEmpty) {
            return PAYMENT_TYPE_LOAN;
        }
        throw new ServiceException("请完整选择付款方式参数");
    }

    private void validatePaymentParams(CreateOrderDTO dto, String paymentType) {
        if (dto.getVariantId() == null) {
            throw new ServiceException("请选择车型配置");
        }

        if (dto.getStoreId() == null) {
            throw new ServiceException("请选择提车门店");
        }

        if (!StringUtils.hasText(dto.getVehicleColor())) {
            throw new ServiceException("请选择车辆颜色");
        }

        Integer downPaymentRatio = dto.getDownPaymentRatio();
        Integer loanYears = dto.getLoanYears();

        if (PAYMENT_TYPE_FULL.equals(paymentType)) {
            boolean mixedInput = (downPaymentRatio != null && downPaymentRatio != 0)
                || (loanYears != null && loanYears != 0);
            if (mixedInput) {
                throw new ServiceException("全款订单不允许传入贷款参数");
            }
            return;
        }

        if (downPaymentRatio == null || downPaymentRatio <= 0) {
            throw new ServiceException("贷款订单首付比例必须大于 0");
        }
        if (loanYears == null || loanYears <= 0) {
            throw new ServiceException("贷款订单贷款年限必须大于 0");
        }
        if (downPaymentRatio >= 100) {
            throw new ServiceException("贷款订单首付比例必须小于 100");
        }
    }

    private CalculatePriceVo buildPriceVo(CreateOrderDTO dto, String paymentType) {
        if (PAYMENT_TYPE_FULL.equals(paymentType)) {
            return priceCalculateService.calculateFullPayment(dto.getVariantId(), dto.getPackageId());
        }

        CalculatePriceDto priceDto = new CalculatePriceDto();
        priceDto.setVariantId(dto.getVariantId());
        priceDto.setPackageId(dto.getPackageId());
        priceDto.setDownPaymentRatio(dto.getDownPaymentRatio());
        priceDto.setLoanYears(dto.getLoanYears());
        return priceCalculateService.calculate(priceDto);
    }

    private String resolveCreateBy(DistUser currentUser) {
        try {
            return SecurityUtils.getUsername();
        } catch (ServiceException ignored) {
            if (currentUser != null && StringUtils.hasText(currentUser.getUsername())) {
                return currentUser.getUsername();
            }
            return "app";
        }
    }

    private OrderDetailVo buildOrderDetailVo(CarOrder order) {
        CarOrderInfo info = carOrderInfoMapper.selectById(order.getId());
        return buildOrderDetailVo(order, info);
    }

    /**
     * 订单创建完成时可传入同一事务中新建的快照，避免重复查询；其他详情场景仍从数据库加载快照。
     */
    private OrderDetailVo buildOrderDetailVo(CarOrder order, CarOrderInfo info) {
        OrderDetailVo vo = new OrderDetailVo();
        BeanUtils.copyProperties(order, vo);
        if (info != null) {
            BeanUtils.copyProperties(info, vo);
        }
        fillCustomerInfo(vo, order);
        return vo;
    }

    /**
     * 当前下单接口还没有单独传购车客户，先用当前登录分销用户作为客户归属。
     */
    private Long resolveCustomerUserId(Long distUserId, DistUser currentUser) {
        if (distUserId == null || currentUser == null) {
            throw new ServiceException("当前下单用户信息不完整");
        }
        return distUserId;
    }

    private String generateOrderNo()
    {
        String datePrefix = "DD" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        LambdaQueryWrapper<CarOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(CarOrder::getOrderNo, datePrefix)
               .orderByDesc(CarOrder::getOrderNo)
               .last("limit 1");
        CarOrder latest = distOrderMapper.selectOne(wrapper);
        int seq = 1;
        if (latest != null && latest.getOrderNo() != null
                && latest.getOrderNo().length() == datePrefix.length() + 6) {
            try {
                seq = Integer.parseInt(latest.getOrderNo().substring(datePrefix.length())) + 1;
            } catch (NumberFormatException ignored) {
            }
        }
        return datePrefix + String.format("%06d", seq);
    }

    private void fillDeliveryOwnerPreview(OrderManagePageVo record) {
        DeliveryOwnerPreviewVO preview = deliveryRuleConfigService.resolveDeliveryOwnerPreview(
            record.getUserId(), record.getStoreId()
        );
        record.setCurrentDeliveryOwnerType(preview.getOwnerType());
        record.setCurrentDeliveryOwnerName(preview.getOwnerName());
        record.setCurrentDeliveryOwnerRemark(preview.getOwnerRemark());
    }

    /**
     * 收款和交付会改变订单与质保事实，只允许已经领取该订单的实际经办人执行。
     * 数据范围用于读取和分派，不足以代表具备确认业务事实的操作资格。
     */
    private void assertCurrentHandler(CarOrder order) {
        if (order.getHandlerSysUserId() == null || !Objects.equals(order.getHandlerSysUserId(), SecurityUtils.getUserId())) {
            throw new ServiceException("请先领取订单，仅订单经办人可确认收款或交付");
        }
    }

    /**
     * 未领取订单没有经办人和经办部门，不能用详情校验直接判断归属。此处严格复用数据范围策略：
     * 全部数据范围可领取，"仅本人"工作台可领取未分派任务，部门范围和无范围账号不可通过订单 ID 越权抢单。
     */
    private void assertUnassignedOrderClaimable(DepartmentTaskScopePolicy.Scope scope) {
        if (scope.type() == DepartmentTaskScopePolicy.ScopeType.ALL
            || (scope.type() == DepartmentTaskScopePolicy.ScopeType.SELF && scope.includeUnassigned())) {
            return;
        }
        throw new ServiceException("当前数据范围不允许领取未分派订单");
    }

    private void assertOrderAccessible(CarOrder order) {
        DepartmentTaskScopePolicy.Scope departmentScope = resolveDepartmentScope();
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.ALL) {
            return;
        }
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.SELF
            && (Objects.equals(order.getHandlerSysUserId(), departmentScope.userId())
                || (departmentScope.includeUnassigned() && order.getHandlerSysUserId() == null))) {
            return;
        }
        if (departmentScope.type() == DepartmentTaskScopePolicy.ScopeType.DEPARTMENT) {
            if (Objects.equals(order.getHandlerDeptId(), departmentScope.deptId())) {
                return;
            }
            if (departmentScope.includeDescendants() && order.getHandlerDeptId() != null) {
                SysDept handlerDept = sysDeptMapper.selectDeptById(order.getHandlerDeptId());
                String ancestors = handlerDept == null ? null : handlerDept.getAncestors();
                if (ancestors != null && java.util.Arrays.asList(ancestors.split(","))
                    .contains(String.valueOf(departmentScope.deptId()))) {
                    return;
                }
            }
        }
        throw new ServiceException("无权访问当前订单数据");
    }

    private DepartmentTaskScopePolicy.Scope resolveDepartmentScope() {
        if (SecurityUtils.isAdmin()) {
            return DepartmentTaskScopePolicy.resolve("1", SecurityUtils.getUserId(), SecurityUtils.getDeptId());
        }
        String scope = SecurityUtils.getLoginUser().getUser().getRoles().stream()
            .map(role -> role.getDataScope())
            .filter(Objects::nonNull)
            .min((left, right) -> Integer.compare(scopePriority(left), scopePriority(right)))
            .orElse(null);
        return DepartmentTaskScopePolicy.resolve(scope, SecurityUtils.getUserId(), SecurityUtils.getDeptId());
    }

    private int scopePriority(String scope) {
        if ("1".equals(scope)) return 1;
        if ("4".equals(scope)) return 2;
        if ("3".equals(scope)) return 3;
        if ("5".equals(scope)) return 4;
        return 100;
    }

    /**
     * 客户资料以 dist_user 为准，car_order_info 只保存车辆、价格、金融等订单事实快照。
     * 如果历史订单没有 customerUserId，则退回使用下单人 userId，兼容旧数据。
     */
    private void fillCustomerInfo(OrderDetailVo vo, CarOrder order) {
        Long customerUserId = order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        if (customerUserId == null) {
            return;
        }
        DistUser customer = distUserService.getById(customerUserId);
        if (customer == null) {
            return;
        }
        vo.setCustomerName(resolveUserDisplayName(customer));
        vo.setCustomerPhone(customer.getPhone());
    }

    private String resolveUserDisplayName(DistUser user) {
        if (user == null) {
            return null;
        }
        if (StringUtils.hasText(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.hasText(user.getUsername())) {
            return user.getUsername().trim();
        }
        return String.valueOf(user.getId());
    }
}
