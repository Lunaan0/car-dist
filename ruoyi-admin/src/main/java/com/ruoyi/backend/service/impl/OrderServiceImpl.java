package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.dto.OrderServiceFeeUpdateDTO;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.enums.SettlementStatus;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.DistAccessScopeService;
import com.ruoyi.backend.service.IDistAgentSnapshotService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IOrderService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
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
    private static final String DELIVERY_RULE_INDEPENDENT_KEY = "dist.delivery.independent.enabled";
    private static final String DELIVERY_RULE_EMPLOYEE_PRIORITY_KEY = "dist.delivery.employee.priority.enabled";

    private final DistOrderMapper distOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final PriceCalculateService priceCalculateService;
    private final IDistUserService distUserService;
    private final IDistAgentSnapshotService distAgentSnapshotService;
    private final IDistStoreService distStoreService;
    private final ISysConfigService sysConfigService;
    private final DistAccessScopeService distAccessScopeService;

    @Override
    @Transactional
    public CarOrder createOrder(CreateOrderDTO dto)
    {
//        Long distUserId = AppUserContext.getDistUserId();
//        if (distUserId == null) {
//            throw new ServiceException("当前用户未登录");
//        }
        // TODO 这里没有对接前端获取不到数据，先测试
        Long distUserId = 7L;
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
        order.setCreateBy(SecurityUtils.getUsername());

        int rows = distOrderMapper.insert(order);
        if (rows != 1) {
            throw new ServiceException("创建订单失败");
        }

        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(order.getId());
        info.setCustomerName(currentUser.getUsername());
        info.setCustomerPhone(currentUser.getPhone());
        info.setVariantId(dto.getVariantId());
        info.setDownPaymentRatio(priceVo.getDownPaymentRatio());
        info.setLoanYears(priceVo.getLoanYears());
        info.setCarPriceCents(priceVo.getCarPriceCents());
        info.setDownPaymentCents(priceVo.getDownPaymentCents());
        info.setLoanAmountCents(priceVo.getLoanAmountCents());
        info.setMonthlyPaymentCents(priceVo.getMonthlyPaymentCents());
        info.setTotalCents(priceVo.getTotalLandingCents());

        rows = carOrderInfoMapper.insert(info);
        if (rows != 1) {
            throw new ServiceException("保存算价信息失败");
        }

        List<DistUser> chain = distUserService.traceUpline(customerUserId);
        distAgentSnapshotService.createSnapshot(order.getId(), customerUserId, chain);

        return order;
    }

    @Override
    public IPage<OrderManagePageVo> listPage(OrderPageDTO pageDTO)
    {
        int pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        int pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<OrderManagePageVo> page = new Page<>(pageNum, pageSize);
        List<Long> userIds = distAccessScopeService.resolveScopedUserIds(true);
        List<Long> storeIds = resolveVisibleOrderStoreIds(userIds);
        if ((userIds != null && userIds.isEmpty()) && (storeIds != null && storeIds.isEmpty())) {
            page.setRecords(java.util.Collections.emptyList());
            page.setTotal(0);
            return page;
        }
        IPage<OrderManagePageVo> result = distOrderMapper.selectPageWithCustomer(page, pageDTO, userIds, storeIds);
        boolean independentEnabled = Boolean.parseBoolean(sysConfigService.selectConfigByKey(DELIVERY_RULE_INDEPENDENT_KEY));
        boolean employeePriorityEnabled = Boolean.parseBoolean(sysConfigService.selectConfigByKey(DELIVERY_RULE_EMPLOYEE_PRIORITY_KEY));
        for (OrderManagePageVo record : result.getRecords()) {
            fillDeliveryOwnerPreview(record, independentEnabled, employeePriorityEnabled);
        }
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
        CarOrderInfo info = carOrderInfoMapper.selectOne(
            new LambdaQueryWrapper<CarOrderInfo>().eq(CarOrderInfo::getOrderId, id));

        OrderDetailVo vo = new OrderDetailVo();
        BeanUtils.copyProperties(order, vo);
        if (info != null) {
            BeanUtils.copyProperties(info, vo);
        }
        return vo;
    }

    @Override
    @Transactional
    public void updateServiceFee(OrderServiceFeeUpdateDTO dto) {
        CarOrder order = distOrderMapper.selectById(dto.getId());
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        assertOrderAccessible(order);
        SettlementStatus settlementStatus;
        try {
            settlementStatus = SettlementStatus.valueOf(dto.getServiceFeeStatus().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException("交付服务费结算状态不合法");
        }
        order.setServiceFee(dto.getServiceFee());
        order.setServiceFeeStatus(settlementStatus);
        order.setUpdateBy(SecurityUtils.getUsername());
        if (distOrderMapper.updateById(order) != 1) {
            throw new ServiceException("更新交付服务费失败");
        }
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
            return priceCalculateService.calculateFullPayment(dto.getVariantId());
        }

        CalculatePriceDto priceDto = new CalculatePriceDto();
        priceDto.setVariantId(dto.getVariantId());
        priceDto.setDownPaymentRatio(dto.getDownPaymentRatio());
        priceDto.setLoanYears(dto.getLoanYears());
        return priceCalculateService.calculate(priceDto);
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
            } catch (NumberFormatException ignored) { }
        }
        return datePrefix + String.format("%06d", seq);
    }

    private void fillDeliveryOwnerPreview(OrderManagePageVo record, boolean independentEnabled, boolean employeePriorityEnabled) {
        if (!independentEnabled) {
            record.setCurrentDeliveryOwnerType("disabled");
            record.setCurrentDeliveryOwnerName("未启用独立结算");
            record.setCurrentDeliveryOwnerRemark("当前仅展示规则关闭状态，不作为冻结台账");
            return;
        }

        DistUser orderUser = record.getUserId() != null ? distUserService.getById(record.getUserId()) : null;
        if (employeePriorityEnabled && orderUser != null && Boolean.TRUE.equals(orderUser.getIsStoreEmployee())) {
            record.setCurrentDeliveryOwnerType("employee");
            record.setCurrentDeliveryOwnerName(resolveDistUserDisplayName(orderUser));
            record.setCurrentDeliveryOwnerRemark("当前按门店正式员工优先规则预览");
            return;
        }

        DistStore store = record.getStoreId() != null ? distStoreService.getById(record.getStoreId()) : null;
        if (store != null) {
            record.setCurrentDeliveryOwnerType("store");
            record.setCurrentDeliveryOwnerName(store.getStoreName());
            record.setCurrentDeliveryOwnerRemark("当前按门店主体承接规则预览");
            return;
        }

        record.setCurrentDeliveryOwnerType("unknown");
        record.setCurrentDeliveryOwnerName("未匹配归属");
        record.setCurrentDeliveryOwnerRemark("订单缺少可用门店或业务员信息");
    }

    private String resolveDistUserDisplayName(DistUser distUser) {
        if (distUser == null) {
            return "";
        }
        if (org.springframework.util.StringUtils.hasText(distUser.getRealName())) {
            return distUser.getRealName();
        }
        return distUser.getUsername();
    }

    private void assertOrderAccessible(CarOrder order) {
        if (order == null || distAccessScopeService.hasFullAccess()) {
            return;
        }
        boolean accessible = false;
        if (order.getUserId() != null) {
            List<Long> userIds = distAccessScopeService.resolveScopedUserIds(true);
            accessible = userIds == null || userIds.contains(order.getUserId());
        }
        if (!accessible && order.getUserId() == null && order.getStoreId() != null) {
            List<Long> storeIds = resolveVisibleOrderStoreIds(distAccessScopeService.resolveScopedUserIds(true));
            accessible = storeIds == null || storeIds.contains(order.getStoreId());
        }
        if (!accessible) {
            throw new ServiceException("无权访问当前订单数据");
        }
    }

    private List<Long> resolveVisibleOrderStoreIds(List<Long> userIds) {
        if (userIds == null) {
            return null;
        }
        if (userIds.isEmpty()) {
            return Collections.emptyList();
        }
        return distUserService.listByIds(userIds).stream()
            .filter(Objects::nonNull)
            .filter(item -> item.getLevel() == DistUserLevel.STORE)
            .map(DistUser::getStoreId)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
    }
}
