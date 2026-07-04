package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.entity.vo.CarVariantVo;
import com.ruoyi.backend.enums.CarStatus;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.PriceCalculateService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * <p>
 * 车型主数据服务实现类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Service
@RequiredArgsConstructor
public class CarModelServiceImpl extends ServiceImpl<CarModelMapper, CarModel> implements ICarModelService {
    /**
     * 这里是获取最低月供的比例
     */
    private static final int DEFAULT_DOWN_PAYMENT_RATIO = 40;
    private static final int DEFAULT_LOAN_YEARS = 4;

    private final PriceCalculateService priceCalculateService;
    private final ICarVariantService carVariantService;
    private final ObjectMapper objectMapper;

    @Override
    public CarModelDetailVo getInfoById(Long id) {
        CarModelDetailVo vo = baseMapper.getInfoById(id);
        if (vo == null) {
            return null;
        }

        List<CarVariantVo> variantList = loadVariantList(id);
        vo.setVariantList(variantList);
        vo.setDefaultVariantId(resolveDefaultVariantId(variantList, vo.getDisplayVariantId()));
        vo.setDefaultPrice(resolveDefaultPrice(variantList, vo.getDefaultVariantId(), vo.getMinPriceCents()));
        vo.setDefaultDownPaymentRatio(DEFAULT_DOWN_PAYMENT_RATIO);
        vo.setDefaultLoanYears(DEFAULT_LOAN_YEARS);
        fillDetailDisplayFields(vo);
        return vo;
    }

    @Override
    public List<CarModelVo> getList(Integer statusCode) {
        List<CarModelVo> list = baseMapper.getList(statusCode);
        if (CollectionUtils.isEmpty(list)) {
            return Collections.emptyList();
        }
        for (CarModelVo carModelVo : list) {
            fillCardDisplayFields(carModelVo);
        }
        return list;
    }

    private List<CarVariantVo> loadVariantList(Long modelId) {
        List<CarVariant> variants = carVariantService.list(
            new LambdaQueryWrapper<CarVariant>()
                .eq(CarVariant::getModelId, modelId)
                .orderByDesc(CarVariant::getIsDefault)
                .orderByAsc(CarVariant::getPriceCents)
                .orderByAsc(CarVariant::getId));
        if (CollectionUtils.isEmpty(variants)) {
            return Collections.emptyList();
        }
        return variants.stream().map(this::toVariantVo).toList();
    }

    private CarVariantVo toVariantVo(CarVariant variant) {
        CarVariantVo vo = new CarVariantVo();
        BeanUtils.copyProperties(variant, vo);
        vo.setFeatures(parseFeatures(variant.getFeatures()));
        return vo;
    }

    private List<String> parseFeatures(String features) {
        if (!StringUtils.hasText(features)) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(
                features,
                objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (IOException ignored) {
            return Collections.emptyList();
        }
    }

    private Long resolveDefaultVariantId(List<CarVariantVo> variantList, Long displayVariantId) {
        return variantList.stream()
            .filter(item -> Boolean.TRUE.equals(item.getIsDefault()))
            .map(CarVariantVo::getId)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(displayVariantId);
    }

    private Long resolveDefaultPrice(List<CarVariantVo> variantList, Long defaultVariantId, Long fallbackPrice) {
        if (defaultVariantId == null) {
            return fallbackPrice;
        }
        return variantList.stream()
            .filter(item -> defaultVariantId.equals(item.getId()))
            .map(CarVariantVo::getPriceCents)
            .findFirst()
            .orElse(fallbackPrice);
    }

    private void fillDetailDisplayFields(CarModelDetailVo carModelVo) {
        if (carModelVo.getMinPriceCents() != null) {
            carModelVo.setMinMonthlyPaymentCents(
                priceCalculateService.getMinMonthlyPaymentCents(carModelVo.getMinPriceCents()));
            carModelVo.setPriceText(CalculatePriceVo.toWan(carModelVo.getMinPriceCents()) + "万起");
            carModelVo.setMonthlyPaymentText("月付" + formatMonthlyPayment(
                priceCalculateService.getMinMonthlyPaymentCents(carModelVo.getMinPriceCents())));
        }

        CarStatus status = carModelVo.getStatus();
        if (status != null) {
            carModelVo.setStatusText(status.getName());
        }
        carModelVo.setSpecSummary(buildSpecSummary(
            carModelVo.getDisplayRangeKm(),
            carModelVo.getDisplayDriveType(),
            carModelVo.getDisplayVariantName()));
    }

    private void fillCardDisplayFields(CarModelVo carModelVo) {
        if (carModelVo.getMinPriceCents() != null) {
            carModelVo.setMinMonthlyPaymentCents(
                priceCalculateService.getMinMonthlyPaymentCents(carModelVo.getMinPriceCents()));
            carModelVo.setPriceText(CalculatePriceVo.toWan(carModelVo.getMinPriceCents()) + "万起");
        }

        if (carModelVo.getDisplayPriceCents() != null) {
            carModelVo.setDisplayMonthlyPaymentCents(
                priceCalculateService.getMinMonthlyPaymentCents(carModelVo.getDisplayPriceCents()));
        }

        Long monthlyPaymentCents = carModelVo.getDisplayMonthlyPaymentCents() != null
            ? carModelVo.getDisplayMonthlyPaymentCents()
            : carModelVo.getMinMonthlyPaymentCents();
        if (monthlyPaymentCents != null) {
            carModelVo.setMonthlyPaymentText("月付" + formatMonthlyPayment(monthlyPaymentCents));
        }

        CarStatus status = carModelVo.getStatus();
        if (status != null) {
            carModelVo.setStatusText(status.getName());
        }

        carModelVo.setSpecSummary(buildSpecSummary(
            carModelVo.getDisplayRangeKm(),
            carModelVo.getDisplayDriveType(),
            carModelVo.getDisplayVariantName()));
    }

    private String buildSpecSummary(Integer rangeKm, String driveType, String variantName) {
        if (rangeKm == null && !StringUtils.hasText(driveType) && !StringUtils.hasText(variantName)) {
            return null;
        }

        StringBuilder builder = new StringBuilder();
        if (rangeKm != null) {
            builder.append("续航 ").append(rangeKm).append("km");
        }
        appendSpecPart(builder, driveType);
        appendSpecPart(builder, variantName);
        return builder.toString();
    }

    private void appendSpecPart(StringBuilder builder, String part) {
        if (!StringUtils.hasText(part)) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(" · ");
        }
        builder.append(part);
    }

    private String formatMonthlyPayment(Long cents) {
        return String.valueOf(Math.round(cents / 100.0d));
    }
}
