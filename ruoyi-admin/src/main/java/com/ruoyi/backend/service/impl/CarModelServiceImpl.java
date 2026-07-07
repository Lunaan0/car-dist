package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.dto.CarModelAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;
import com.ruoyi.backend.entity.vo.CarModelAdminVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;
import com.ruoyi.backend.entity.vo.CarVariantVo;
import com.ruoyi.backend.enums.CarCategory;
import com.ruoyi.backend.enums.CarStatus;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.service.ICarModelService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.PriceCalculateService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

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

    @Override
    public IPage<CarModelAdminVo> listAdminPage(CarModelAdminQueryDTO queryDTO) {
        int pageNum = queryDTO.getPageNum() != null ? queryDTO.getPageNum() : 1;
        int pageSize = queryDTO.getPageSize() != null ? queryDTO.getPageSize() : 10;
        Page<CarModel> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<CarModel> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.and(org.springframework.util.StringUtils.hasText(queryDTO.getKeyword()), wrapper ->
            wrapper.like(CarModel::getName, queryDTO.getKeyword())
                .or()
                .like(CarModel::getCode, queryDTO.getKeyword()));
        queryWrapper.like(org.springframework.util.StringUtils.hasText(queryDTO.getBrand()),
            CarModel::getBrand, queryDTO.getBrand());
        queryWrapper.eq(queryDTO.getStatusCode() != null, CarModel::getStatus,
            queryDTO.getStatusCode() != null ? CarStatus.getByCode(queryDTO.getStatusCode()) : null);
        queryWrapper.eq(org.springframework.util.StringUtils.hasText(queryDTO.getCategoryName()),
            CarModel::getCategory,
            org.springframework.util.StringUtils.hasText(queryDTO.getCategoryName())
                ? CarCategory.getByName(queryDTO.getCategoryName())
                : null);
        queryWrapper.eq(queryDTO.getIsActive() != null, CarModel::getIsActive, queryDTO.getIsActive());
        queryWrapper.orderByAsc(CarModel::getSortOrder).orderByDesc(CarModel::getCreateTime);

        IPage<CarModel> entityPage = page(page, queryWrapper);
        List<Long> modelIds = entityPage.getRecords().stream().map(CarModel::getId).filter(Objects::nonNull).toList();
        Map<Long, List<CarVariant>> variantMap = buildVariantMap(modelIds);
        return entityPage.convert(model -> toAdminVo(model, variantMap.get(model.getId())));
    }

    @Override
    public CarModel getAdminInfoById(Long id) {
        CarModel carModel = getById(id);
        if (carModel == null) {
            throw new ServiceException("车型不存在");
        }
        return carModel;
    }

    @Override
    public void addCarModel(CarModel carModel) {
        validateCarModel(carModel);
        if (carModel.getIsActive() == null) {
            carModel.setIsActive(Boolean.TRUE);
        }
        if (carModel.getSortOrder() == null) {
            carModel.setSortOrder(0);
        }
        carModel.setCreateBy(SecurityUtils.getUsername());
        if (!save(carModel)) {
            throw new ServiceException("新增车型失败");
        }
    }

    @Override
    public void editCarModel(CarModel carModel) {
        if (carModel.getId() == null) {
            throw new ServiceException("车型ID不能为空");
        }
        validateCarModel(carModel);
        carModel.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(carModel)) {
            throw new ServiceException("修改车型失败");
        }
    }

    @Override
    public void removeCarModels(Long[] ids) {
        List<Long> idList = Arrays.asList(ids);
        Long variantCount = carVariantService.count(new LambdaQueryWrapper<CarVariant>().in(CarVariant::getModelId, idList));
        if (variantCount != null && variantCount > 0) {
            throw new ServiceException("请先删除车型下的套餐配置后再删除车型");
        }
        if (!removeByIds(idList)) {
            throw new ServiceException("删除车型失败");
        }
    }

    private List<CarVariantVo> loadVariantList(Long modelId) {
        List<CarVariant> variants = carVariantService.listByModelId(modelId);
        if (CollectionUtils.isEmpty(variants)) {
            return Collections.emptyList();
        }
        return variants.stream().map(this::toVariantVo).toList();
    }

    private Map<Long, List<CarVariant>> buildVariantMap(List<Long> modelIds) {
        if (CollectionUtils.isEmpty(modelIds)) {
            return Collections.emptyMap();
        }
        List<CarVariant> variants = carVariantService.list(new LambdaQueryWrapper<CarVariant>()
            .in(CarVariant::getModelId, modelIds)
            .orderByDesc(CarVariant::getIsDefault)
            .orderByAsc(CarVariant::getPriceCents)
            .orderByAsc(CarVariant::getId));
        if (CollectionUtils.isEmpty(variants)) {
            return Collections.emptyMap();
        }
        return variants.stream().collect(Collectors.groupingBy(CarVariant::getModelId, HashMap::new, Collectors.toList()));
    }

    private CarModelAdminVo toAdminVo(CarModel model, List<CarVariant> variants) {
        CarModelAdminVo vo = new CarModelAdminVo();
        BeanUtils.copyProperties(model, vo);
        if (CollectionUtils.isEmpty(variants)) {
            vo.setVariantCount(0);
            return vo;
        }
        vo.setVariantCount(variants.size());
        vo.setMinPriceCents(variants.stream().map(CarVariant::getPriceCents).filter(Objects::nonNull).min(Long::compareTo).orElse(null));
        vo.setMaxPriceCents(variants.stream().map(CarVariant::getPriceCents).filter(Objects::nonNull).max(Long::compareTo).orElse(null));
        CarVariant defaultVariant = variants.stream()
            .filter(item -> Boolean.TRUE.equals(item.getIsDefault()))
            .findFirst()
            .orElseGet(() -> variants.stream().min(Comparator.comparing(CarVariant::getId)).orElse(null));
        if (defaultVariant != null) {
            vo.setDefaultVariantId(defaultVariant.getId());
            vo.setDefaultVariantName(defaultVariant.getName());
            vo.setDefaultPriceCents(defaultVariant.getPriceCents());
        }
        return vo;
    }

    private void validateCarModel(CarModel carModel) {
        Long currentId = carModel.getId() == null ? -1L : carModel.getId();
        if (!org.springframework.util.StringUtils.hasText(carModel.getCode())) {
            throw new ServiceException("车型编码不能为空");
        }
        if (!org.springframework.util.StringUtils.hasText(carModel.getName())) {
            throw new ServiceException("车型名称不能为空");
        }
        if (carModel.getCategory() == null) {
            throw new ServiceException("车型类别不能为空");
        }
        if (carModel.getStatus() == null) {
            throw new ServiceException("车源状态不能为空");
        }
        boolean codeExists = count(new LambdaQueryWrapper<CarModel>()
            .eq(CarModel::getCode, carModel.getCode())
            .ne(CarModel::getId, currentId)) > 0;
        if (codeExists) {
            throw new ServiceException("车型编码已存在");
        }
        boolean nameExists = count(new LambdaQueryWrapper<CarModel>()
            .eq(CarModel::getName, carModel.getName())
            .ne(CarModel::getId, currentId)) > 0;
        if (nameExists) {
            throw new ServiceException("车型名称已存在");
        }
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
