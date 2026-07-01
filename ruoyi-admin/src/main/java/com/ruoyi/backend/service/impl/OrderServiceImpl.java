package com.ruoyi.backend.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistOrder;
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
import com.ruoyi.backend.context.AppUserContext;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService
{
    private final DistOrderMapper distOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final PriceCalculateService priceCalculateService;
    private final IDistUserService distUserService;
    private final IDistAgentSnapshotService distAgentSnapshotService;

    @Override
    @Transactional
    public DistOrder createOrder(CreateOrderDTO dto)
    {
        // 1. 获取当前下单用户（从AppTokenFilter注入的ThreadLocal获取）
        Long distUserId = AppUserContext.getDistUserId();
        if (distUserId == null) {
            throw new ServiceException("用户未登录");
        }
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            throw new ServiceException("当前用户不存");
        }

        // 2. 算价校验
        CalculatePriceDto priceDto = new CalculatePriceDto();
        priceDto.setVariantId(dto.getVariantId());
        priceDto.setDownPaymentRatio(dto.getDownPaymentRatio());
        priceDto.setLoanYears(dto.getLoanYears());
        CalculatePriceVo priceVo = priceCalculateService.calculate(priceDto);

        // 3. 创建订单主记
        DistOrder order = new DistOrder();
        order.setOrderNo(generateOrderNo());
        order.setUserId(distUserId);
        order.setReferrerUserId(currentUser.getReferrerId());
        order.setStoreId(dto.getStoreId());
        order.setOrderType("new_car");
        order.setOrderStatus("pending");
        order.setCommissionStatus("unsettled");
        order.setServiceFee(0L);
        order.setServiceFeeStatus("unsettled");
        order.setTotalAmount(priceVo.getCarPriceCents());
        order.setCreateBy(SecurityUtils.getUsername());

        // 车主下单时，customerUserId = 自己
        if ("owner".equals(currentUser.getRoleType())) {
            order.setCustomerUserId(distUserId);
        }

        int rows = distOrderMapper.insert(order);
        if (rows != 1) {
            throw new ServiceException("创建订单失败");
        }

        // 4. 创建算价明细（客户信息从当前用户获取�?
        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(order.getId());
        info.setCustomerName(currentUser.getUsername());
        info.setCustomerPhone(currentUser.getPhone());
        info.setVariantId(dto.getVariantId());
        info.setDownPaymentRatio(dto.getDownPaymentRatio());
        info.setLoanYears(dto.getLoanYears());
        info.setCarPriceCents(priceVo.getCarPriceCents());
        info.setDownPaymentCents(priceVo.getDownPaymentCents());
        info.setLoanAmountCents(priceVo.getLoanAmountCents());
        info.setMonthlyPaymentCents(priceVo.getMonthlyPaymentCents());
        info.setTotalCents(priceVo.getTotalLandingCents());

        rows = carOrderInfoMapper.insert(info);
        if (rows != 1) {
            throw new ServiceException("保存算价信息失败");
        }

        // 5. 固化六级代理链路快照
        List<DistUser> chain = distUserService.traceUpline(distUserId);
        if (!chain.isEmpty()) {
            distAgentSnapshotService.createSnapshot(order.getId(), order.getCustomerUserId(), chain);
        }

        return order;
    }

    @Override
    public IPage<DistOrder> listPage(OrderPageDTO pageDTO)
    {
        int pageNum = pageDTO.getPageNum() != null ? pageDTO.getPageNum() : 1;
        int pageSize = pageDTO.getPageSize() != null ? pageDTO.getPageSize() : 10;
        Page<DistOrder> page = new Page<>(pageNum, pageSize);

        return distOrderMapper.selectPageWithCustomer(page, pageDTO);
    }

    @Override
    public OrderDetailVo getDetail(Long id)
    {
        DistOrder order = distOrderMapper.selectById(id);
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

    private String generateOrderNo()
    {
        String datePrefix = "DD" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        LambdaQueryWrapper<DistOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.likeRight(DistOrder::getOrderNo, datePrefix)
               .orderByDesc(DistOrder::getOrderNo)
               .last("limit 1");
        DistOrder latest = distOrderMapper.selectOne(wrapper);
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