package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.dto.CreateOrderDTO;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.OrderDetailVo;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.IDistAgentSnapshotService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.IOrderService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService
{
    private static final String PAYMENT_TYPE_FULL = "full";
    private static final String PAYMENT_TYPE_LOAN = "loan";

    private final DistOrderMapper distOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final PriceCalculateService priceCalculateService;
    private final IDistUserService distUserService;
    private final IDistAgentSnapshotService distAgentSnapshotService;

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
        order.setPaymentType(paymentType);
        order.setOrderStatus("pending");
        order.setCommissionStatus("unsettled");
        order.setServiceFee(0L);
        order.setServiceFeeStatus("unsettled");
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
    public IPage<CarOrder> listPage(OrderPageDTO pageDTO)
    {
        int pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        int pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<CarOrder> page = new Page<>(pageNum, pageSize);

        return distOrderMapper.selectPageWithCustomer(page, pageDTO);
    }

    @Override
    public OrderDetailVo getDetail(Long id)
    {
        CarOrder order = distOrderMapper.selectById(id);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }

        CarOrderInfo info = carOrderInfoMapper.selectOne(
            new LambdaQueryWrapper<CarOrderInfo>().eq(CarOrderInfo::getOrderId, id));

        OrderDetailVo vo = new OrderDetailVo();
        BeanUtils.copyProperties(order, vo);
        if (info != null) {
            BeanUtils.copyProperties(info, vo);
        }
        return vo;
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
}
