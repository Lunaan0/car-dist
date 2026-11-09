package com.ruoyi.server.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.dto.CarModelAdminQueryDTO;
import com.ruoyi.server.entity.dto.CarModelAdminSaveDTO;
import com.ruoyi.server.entity.vo.CalculatePriceVo;
import com.ruoyi.server.entity.vo.CarModelAdminVo;
import com.ruoyi.server.entity.vo.CarModelDetailVo;
import com.ruoyi.server.entity.vo.CarModelVo;
import com.ruoyi.server.entity.vo.CarVariantVo;
import com.ruoyi.server.enums.CarCategory;
import com.ruoyi.server.enums.CarStatus;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.service.ICarModelService;
import com.ruoyi.server.service.ICarVariantService;
import com.ruoyi.server.service.ICarSalePackageService;
import com.ruoyi.server.service.PriceCalculateService;
import com.ruoyi.server.utils.EnumUtils;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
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
 * 车型主数据及 App 查询聚合服务。
 *
 * <p>车型详情由车型主表与版本配置组合而成。版本配置中的默认标记优先于车型表的展示版本字段，
 * 以保证运营人员调整默认版本后，App 查询无需同步修改车型主表。</p>
 *
 * @author author
 * @since 2026-06-30
 */
@Service
@RequiredArgsConstructor
public class CarModelServiceImpl extends ServiceImpl<CarModelMapper, CarModel> implements ICarModelService {
    /**
     * 车型列表在没有用户自选金融方案时使用的统一预估口径：40% 首付、4 年贷款。
     * 实际下单必须以用户选择的方案重新算价，不能复用此预估值。
     */
    private static final int DEFAULT_DOWN_PAYMENT_RATIO = 40;
    private static final int DEFAULT_LOAN_YEARS = 4;
    /** 详情图最多张数，与 CarModelAdminSaveDTO 的 @Size 校验保持一致。 */
    private static final int MAX_DETAIL_IMAGE_COUNT = 5;
    private static final int MAX_DETAIL_IMAGE_KEY_LENGTH = 500;

    private final PriceCalculateService priceCalculateService;
    private final ICarVariantService carVariantService;
    private final ICarSalePackageService carSalePackageService;
    private final ObjectMapper objectMapper;

    /**
     * 组装车型详情并确定默认版本。版本默认标记缺失时回退到 SQL 提供的展示版本，
     * 防止历史车型因未配置默认版本而无法展示价格。
     */
    @Override
    public CarModelDetailVo getInfoById(Long id) {
        CarModelDetailVo vo = baseMapper.getInfoById(id);
        if (vo == null) {
            return null;
        }

        // 详情图保存在主表逗号分隔列中，显式查询拆分后返回（getInfoById 的 SELECT 列表不含该列）
        CarModel carModelEntity = getById(id);
        vo.setDetailImages(splitDetailImages(carModelEntity == null ? null : carModelEntity.getDetailImages()));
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
    public IPage<CarModelVo> getList(Integer statusCode, Integer pageNum, Integer pageSize) {
        return getList(statusCode, pageNum, pageSize, null);
    }

    @Override
    public IPage<CarModelVo> getList(Integer statusCode, Integer pageNum, Integer pageSize, Long storeId) {
        CarStatus carStatus = null;
        if (statusCode!= null) {
            carStatus = EnumUtils.getByCode(CarStatus.class, statusCode);
        }
        int resolvedPageNum = PageUtils.normalizePageNum(pageNum);
        int resolvedPageSize = PageUtils.normalizePageSize(pageSize, 5, 100);
        IPage<CarModelVo> result = baseMapper.getList(
            new Page<>(resolvedPageNum, resolvedPageSize), carStatus == null ? null : carStatus.getCode(), storeId);

        // Keep presentation enrichment after database pagination so this endpoint never
        // loads the full model catalogue merely to render a single App page.
        result.setRecords(result.getRecords().stream().peek(model -> {
            if (model.getVariantId() == null) {
                model.setVariantId(model.getDisplayVariantId());
            }
            Long priceCents = model.getDisplayPriceCents() != null ? model.getDisplayPriceCents() : model.getMinPriceCents();
            if (priceCents != null) {
                model.setMonthlyPayment(priceCalculateService.getMinMonthlyPaymentCents(priceCents));
            }
        }).collect(Collectors.toList()));
        return result;
    }

    @Override
    public IPage<CarModelAdminVo> listAdminPage(CarModelAdminQueryDTO queryDTO) {
        int pageNum = PageUtils.normalizePageNum(queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 100);
        Page<CarModel> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<CarModel> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.and(StringUtils.hasText(queryDTO.getKeyword()), wrapper ->
            wrapper.like(CarModel::getName, queryDTO.getKeyword())
                .or()
                .like(CarModel::getCode, queryDTO.getKeyword()));
        queryWrapper.like(StringUtils.hasText(queryDTO.getBrand()), CarModel::getBrand, queryDTO.getBrand());
        queryWrapper.eq(queryDTO.getStatusCode() != null, CarModel::getStatus,
            queryDTO.getStatusCode() != null ? EnumUtils.getByCode(CarStatus.class, queryDTO.getStatusCode()) : null);
        queryWrapper.eq(StringUtils.hasText(queryDTO.getCategoryName()),
            CarModel::getCategory,
            StringUtils.hasText(queryDTO.getCategoryName()) ? CarCategory.getByName(queryDTO.getCategoryName()) : null);
        queryWrapper.eq(queryDTO.getIsActive() != null, CarModel::getIsActive, queryDTO.getIsActive());
        queryWrapper.orderByAsc(CarModel::getSortOrder).orderByDesc(CarModel::getCreateTime);

        IPage<CarModel> entityPage = page(page, queryWrapper);
        List<Long> modelIds = entityPage.getRecords().stream().map(CarModel::getId).filter(Objects::nonNull).toList();
        Map<Long, List<CarVariant>> variantMap = buildVariantMap(modelIds);
        return entityPage.convert(model -> toAdminVo(model, variantMap.get(model.getId())));
    }

    @Override
    public IPage<String> listDistinctBrands(String keyword, Integer pageNum, Integer pageSize) {
        int resolvedPageNum = PageUtils.normalizePageNum(pageNum);
        int resolvedPageSize = PageUtils.normalizePageSize(pageSize, 20, 100);
        // 品牌目前存储在车型主表的文本字段中，这里只做去重分页查询，不在服务端拼接展示文案。
        // 前端负责把返回的原始品牌字符串展示为候选项，并通过 allow-create 保留手动录入新品牌的能力。
        return baseMapper.selectDistinctBrands(new Page<>(resolvedPageNum, resolvedPageSize), trimToNull(keyword));
    }

    @Override
    public CarModelAdminVo getAdminInfoById(Long id) {
        CarModel carModel = getById(id);
        if (carModel == null) {
            throw new ServiceException("车型不存在");
        }
        return toAdminVo(carModel, carVariantService.listByModelId(id));
    }

    @Override
    public void addCarModel(CarModelAdminSaveDTO saveDTO) {
        addCarModel(toEntity(saveDTO));
    }

    @Override
    public void editCarModel(CarModelAdminSaveDTO saveDTO) {
        editCarModel(toEntity(saveDTO));
    }

    private CarModel toEntity(CarModelAdminSaveDTO saveDTO) {
        CarModel carModel = new CarModel();
        BeanUtils.copyProperties(saveDTO, carModel);
        // List<String> 与实体的逗号分隔 String 类型不同，BeanUtils 会跳过，这里手动拼接
        carModel.setDetailImages(joinDetailImages(saveDTO.getDetailImages()));
        CarCategory category = CarCategory.getByName(saveDTO.getCategory());
        if (category == null) {
            throw new ServiceException("车型类别不合法");
        }
        carModel.setCategory(category);
        carModel.setStatus(EnumUtils.resolveEnum(CarStatus.class, saveDTO.getStatus(), "车源状态不合法"));
        return carModel;
    }

    @Override
    public void addCarModel(CarModel carModel) {
        normalizeCarModel(carModel);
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
        CarModel existing = getById(carModel.getId());
        if (existing == null) {
            throw new ServiceException("车型不存在");
        }
        // 兼容仍只提交 imagePath 的后台客户端；未更换展示图时保留已保存的私有原图路径。
        if (Objects.equals(existing.getImagePath(), carModel.getImagePath())
                && !StringUtils.hasText(carModel.getOriginalImagePath())) {
            carModel.setOriginalImagePath(existing.getOriginalImagePath());
        }
        normalizeCarModel(carModel);
        validateCarModel(carModel);
        carModel.setUpdateBy(SecurityUtils.getUsername());
        LambdaUpdateWrapper<CarModel> updateWrapper = new LambdaUpdateWrapper<CarModel>()
            .eq(CarModel::getId, carModel.getId());
        if (!StringUtils.hasText(carModel.getDetailImages())) {
            // updateById 默认忽略 null 字段；清空全部详情图时需显式置空该列
            updateWrapper.set(CarModel::getDetailImages, null);
        }
        if (!update(carModel, updateWrapper)) {
            throw new ServiceException("修改车型失败");
        }
    }

    @Override
    public void removeCarModels(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择要删除的车型");
        }
        List<Long> idList = Arrays.asList(ids);
        Long variantCount = carVariantService.count(new LambdaQueryWrapper<CarVariant>().in(CarVariant::getModelId, idList));
        if (variantCount != null && variantCount > 0) {
            throw new ServiceException("请先删除车型下的版本配置后再删除车型");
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
        // 实体的逗号分隔字段需拆分后回填编辑表单（BeanUtils 对 String→List 类型不匹配会跳过）
        vo.setDetailImages(splitDetailImages(model.getDetailImages()));
        // 管理端协议返回数据库使用的原始枚举值，避免 @JsonValue 将状态转成文案后无法回填编辑表单。
        vo.setCategory(model.getCategory() == null ? null : model.getCategory().getName());
        vo.setStatus(model.getStatus() == null ? null : model.getStatus().getCode());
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
        if (!StringUtils.hasText(carModel.getCode())) {
            throw new ServiceException("车型编码不能为空");
        }
        if (!StringUtils.hasText(carModel.getName())) {
            throw new ServiceException("车型名称不能为空");
        }
        if (StringUtils.hasText(carModel.getOriginalImagePath())
                && !isCarModelOriginalPath(carModel.getOriginalImagePath())) {
            throw new ServiceException("封面原图路径不合法");
        }
        List<String> detailImages = splitDetailImages(carModel.getDetailImages());
        if (detailImages.size() > MAX_DETAIL_IMAGE_COUNT) {
            throw new ServiceException("详情图最多5张");
        }
        for (String detailImage : detailImages) {
            if (detailImage.length() > MAX_DETAIL_IMAGE_KEY_LENGTH
                    || detailImage.contains("..") || detailImage.contains("\\")) {
                throw new ServiceException("详情图路径不合法");
            }
        }
        if (!StringUtils.hasText(carModel.getBrand())) {
            throw new ServiceException("品牌不能为空");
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

    private void normalizeCarModel(CarModel carModel) {
        carModel.setCode(trimToNull(carModel.getCode()));
        carModel.setName(trimToNull(carModel.getName()));
        carModel.setBrand(trimToNull(carModel.getBrand()));
        carModel.setImagePath(trimToNull(carModel.getImagePath()));
        carModel.setOriginalImagePath(trimToNull(carModel.getOriginalImagePath()));
        // 详情图：拆分清洗后重新拼接，顺带去重并截断到上限张数
        carModel.setDetailImages(joinDetailImages(splitDetailImages(carModel.getDetailImages())));
        carModel.setDescription(trimToNull(carModel.getDescription()));
        carModel.setRemark(trimToNull(carModel.getRemark()));
    }

    /** 将逗号分隔的详情图对象键拆分为列表：去空白、去重，不截断数量（供校验使用）。 */
    private List<String> splitDetailImages(String detailImages) {
        if (!StringUtils.hasText(detailImages)) {
            return Collections.emptyList();
        }
        return Arrays.stream(detailImages.split(","))
            .map(String::trim)
            .filter(item -> StringUtils.hasText(item))
            .distinct()
            .toList();
    }

    /** 将详情图对象键列表清洗拼接为逗号分隔字符串：去空白、去重并截断到最多5张。 */
    private String joinDetailImages(List<String> detailImages) {
        if (CollectionUtils.isEmpty(detailImages)) {
            return null;
        }
        List<String> cleaned = detailImages.stream()
            .filter(item -> StringUtils.hasText(item))
            .map(String::trim)
            .distinct()
            .limit(MAX_DETAIL_IMAGE_COUNT)
            .toList();
        return cleaned.isEmpty() ? null : String.join(",", cleaned);
    }

    private boolean isCarModelOriginalPath(String path) {
        return path.startsWith("car-model/original/") && !path.contains("..") && !path.contains("\\");
    }

    private CarVariantVo toVariantVo(CarVariant variant) {
        CarVariantVo vo = new CarVariantVo();
        BeanUtils.copyProperties(variant, vo);
        vo.setFeatures(parseFeatures(variant.getFeatures()));
        vo.setSpecifications(parseSpecifications(variant.getSpecificationsJson()));
        // 套餐按版本归属，App 只接收已上架项，防止下架套餐仍可被试算或下单。
        vo.setPackageList(carSalePackageService.listByVariantId(variant.getId(), true));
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

    /** 参数格式已在后台保存时校验；这里仍容错处理历史异常数据，避免影响整个车型详情页。 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseSpecifications(String specificationsJson) {
        if (!StringUtils.hasText(specificationsJson)) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(specificationsJson, Map.class);
        } catch (IOException ignored) {
            return Collections.emptyMap();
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

    /**
     * 填充历史 App 协议仍在使用的展示字段。
     *
     * <p>新接口应优先使用 {@code minPriceCents}、{@code minMonthlyPaymentCents}、状态枚举等原始字段，
     * 并在前端生成金额、月供和状态文案。此处保留文本字段仅为兼容已发布的 App 版本。</p>
     */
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
            carModelVo.setStatusText(status.getMessage());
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
