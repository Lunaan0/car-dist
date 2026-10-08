package com.ruoyi.server.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarVehicle;
import com.ruoyi.server.entity.dto.CarVariantAdminSaveDTO;
import com.ruoyi.server.entity.vo.CarVariantAdminVo;
import com.ruoyi.server.enums.DriveType;
import com.ruoyi.server.enums.EnergyType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarVehicleMapper;
import com.ruoyi.server.service.ICarVariantService;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.CarSalePackageMapper;
import com.ruoyi.server.entity.domain.CarSalePackage;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.server.utils.EnumUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.Iterator;

/**
 * <p>
 * 车型配置版本 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
@Service
@RequiredArgsConstructor
public class CarVariantServiceImpl extends ServiceImpl<CarVariantMapper, CarVariant> implements ICarVariantService {

    /** 后台与 App 共同使用的参数编码，防止任意 JSON 字段导致无法统一展示与统计。 */
    private static final Set<String> SPECIFICATION_KEYS = Set.of(
        "lengthMm", "widthMm", "heightMm", "wheelbaseMm", "curbWeightKg",
        "maxPowerKw", "maxTorqueNm", "batteryCapacityKwh", "fastChargeMinutes",
        "zeroToHundredSeconds", "fuelConsumptionLPer100Km");

    private final CarModelMapper carModelMapper;
    private final CarVehicleMapper carVehicleMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final ObjectMapper objectMapper;
    private final CarSalePackageMapper carSalePackageMapper;

    @Override
    public List<CarVariant> listByModelId(Long modelId) {
        return list(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .orderByDesc(CarVariant::getIsDefault)
            .orderByAsc(CarVariant::getPriceCents)
            .orderByAsc(CarVariant::getId));
    }

    @Override
    public List<CarVariantAdminVo> listAdminByModelId(Long modelId) {
        return listByModelId(modelId).stream().map(this::toAdminVo).toList();
    }

    @Override
    public void addCarVariant(CarVariantAdminSaveDTO saveDTO) {
        addCarVariant(toEntity(saveDTO));
    }

    @Override
    public void editCarVariant(CarVariantAdminSaveDTO saveDTO) {
        editCarVariant(toEntity(saveDTO));
    }

    private CarVariant toEntity(CarVariantAdminSaveDTO saveDTO) {
        CarVariant carVariant = new CarVariant();
        BeanUtils.copyProperties(saveDTO, carVariant);
        carVariant.setDriveType(EnumUtils.resolveEnum(DriveType.class, saveDTO.getDriveType(), "驱动形式不合法"));
        carVariant.setEnergyType(EnumUtils.resolveEnum(EnergyType.class, saveDTO.getEnergyType(), "能源类型不合法"));
        return carVariant;
    }

    private CarVariantAdminVo toAdminVo(CarVariant carVariant) {
        CarVariantAdminVo vo = new CarVariantAdminVo();
        BeanUtils.copyProperties(carVariant, vo);
        vo.setDriveType(carVariant.getDriveType() == null ? null : carVariant.getDriveType().getCode());
        vo.setEnergyType(carVariant.getEnergyType() == null ? null : carVariant.getEnergyType().getCode());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addCarVariant(CarVariant carVariant) {
        normalizeCarVariant(carVariant);
        validateCarVariant(carVariant);
        long existingCount = count(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, carVariant.getModelId()));
        // 首个版本必须成为默认版本，后续新增版本未明确指定时按普通版本处理。
        if (existingCount == 0) {
            carVariant.setIsDefault(Boolean.TRUE);
        } else if (carVariant.getIsDefault() == null) {
            carVariant.setIsDefault(Boolean.FALSE);
        }
        if (Boolean.TRUE.equals(carVariant.getIsDefault())) {
            clearDefaultVariant(carVariant.getModelId(), null);
        }
        carVariant.setCreateBy(SecurityUtils.getUsername());
        if (!save(carVariant)) {
            throw new ServiceException("新增车型版本配置失败");
        }
        // 兼容历史数据没有默认标记的情况，任意一次维护后都恢复默认版本约束。
        ensureDefaultVariant(carVariant.getModelId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editCarVariant(CarVariant carVariant) {
        if (carVariant.getId() == null) {
            throw new ServiceException("版本配置ID不能为空");
        }
        CarVariant existing = getById(carVariant.getId());
        if (existing == null) {
            throw new ServiceException("版本配置不存在");
        }
        // 兼容仍只提交 imagePath 的后台客户端；未更换版本图时保留私有原图路径。
        if (Objects.equals(existing.getImagePath(), carVariant.getImagePath())
                && !StringUtils.hasText(carVariant.getOriginalImagePath())) {
            carVariant.setOriginalImagePath(existing.getOriginalImagePath());
        }
        // 版本归属创建后不可变，避免通过篡改 modelId 绕过原车型的默认版本约束和引用检查。
        carVariant.setModelId(existing.getModelId());
        if (carVariant.getIsDefault() == null) {
            carVariant.setIsDefault(existing.getIsDefault());
        }
        normalizeCarVariant(carVariant);
        validateCarVariant(carVariant);
        if (Boolean.TRUE.equals(carVariant.getIsDefault())) {
            clearDefaultVariant(carVariant.getModelId(), carVariant.getId());
        }
        carVariant.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(carVariant)) {
            throw new ServiceException("修改车型版本配置失败");
        }
        if (Boolean.TRUE.equals(existing.getIsDefault()) && !Boolean.TRUE.equals(carVariant.getIsDefault())) {
            assignDefaultVariant(carVariant.getModelId(), carVariant.getId());
        } else {
            ensureDefaultVariant(carVariant.getModelId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCarVariants(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择要删除的版本配置");
        }
        List<CarVariant> variants = listByIds(Arrays.asList(ids));
        if (variants.isEmpty()) {
            throw new ServiceException("版本配置不存在");
        }
        List<Long> variantIds = variants.stream().map(CarVariant::getId).toList();
        Long vehicleCount = carVehicleMapper.selectCount(new LambdaQueryWrapper<CarVehicle>()
            .in(CarVehicle::getVariantId, variantIds));
        if (vehicleCount != null && vehicleCount > 0) {
            throw new ServiceException("该版本配置已关联实车库存，不能删除");
        }
        Long orderCount = carOrderInfoMapper.selectCount(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getVariantId, variantIds));
        if (orderCount != null && orderCount > 0) {
            throw new ServiceException("该版本配置已被历史订单使用，不能删除");
        }
        Long packageCount = carSalePackageMapper.selectCount(new LambdaQueryWrapper<CarSalePackage>()
            .in(CarSalePackage::getVariantId, variantIds));
        if (packageCount != null && packageCount > 0) {
            throw new ServiceException("请先删除该版本下的销售套餐后再删除版本配置");
        }
        Set<Long> affectedModelIds = variants.stream()
            .map(CarVariant::getModelId)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (!removeByIds(variantIds)) {
            throw new ServiceException("删除车型版本配置失败");
        }
        // 批量删除可能同时影响多个车型，逐个补齐默认版本，不能只处理第一条数据所属车型。
        for (Long modelId : affectedModelIds) {
            ensureDefaultVariant(modelId);
        }
    }

    private void validateCarVariant(CarVariant carVariant) {
        if (carVariant.getModelId() == null) {
            throw new ServiceException("所属车型不能为空");
        }
        if (carModelMapper.selectById(carVariant.getModelId()) == null) {
            throw new ServiceException("所属车型不存在");
        }
        if (carVariant.getName() == null || carVariant.getName().trim().isEmpty()) {
            throw new ServiceException("版本名称不能为空");
        }
        if (StringUtils.hasText(carVariant.getOriginalImagePath())
                && !isCarModelOriginalPath(carVariant.getOriginalImagePath())) {
            throw new ServiceException("版本展示原图路径不合法");
        }
        if (carVariant.getPriceCents() == null || carVariant.getPriceCents() < 0) {
            throw new ServiceException("官方售价不能为空且不能小于0");
        }
        if (carVariant.getRangeKm() == null || carVariant.getRangeKm() < 0) {
            throw new ServiceException("续航里程不能为空且不能小于0");
        }
        if (carVariant.getDriveType() == null) {
            throw new ServiceException("驱动形式不能为空");
        }
        if (carVariant.getEnergyType() == null) {
            throw new ServiceException("能源类型不能为空");
        }
        if (carVariant.getSeats() == null || carVariant.getSeats() < 1) {
            throw new ServiceException("座位数不能为空且不能小于1");
        }
        if (carVariant.getWarrantyYears() == null || carVariant.getWarrantyYears() < 0 || carVariant.getWarrantyYears() > 20) {
            throw new ServiceException("质保年限必须在0到20年之间");
        }
        if (carVariant.getWarrantyYears() > 0 && !StringUtils.hasText(carVariant.getWarrantyScope())) {
            throw new ServiceException("提供质保的车型版本必须填写质保范围");
        }
        Long currentId = carVariant.getId() == null ? -1L : carVariant.getId();
        boolean nameExists = count(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, carVariant.getModelId())
            .eq(CarVariant::getName, carVariant.getName())
            .ne(CarVariant::getId, currentId)) > 0;
        if (nameExists) {
            throw new ServiceException("同一车型下版本名称已存在");
        }
    }

    private void normalizeCarVariant(CarVariant carVariant) {
        carVariant.setName(carVariant.getName() == null ? null : carVariant.getName().trim());
        carVariant.setFeatures(normalizeFeatures(carVariant.getFeatures()));
        carVariant.setImagePath(trimToNull(carVariant.getImagePath()));
        carVariant.setOriginalImagePath(trimToNull(carVariant.getOriginalImagePath()));
        carVariant.setSpecificationsJson(normalizeSpecifications(carVariant.getSpecificationsJson()));
        carVariant.setWarrantyScope(trimToNull(carVariant.getWarrantyScope()));
        carVariant.setRemark(trimToNull(carVariant.getRemark()));
    }

    private boolean isCarModelOriginalPath(String path) {
        return path.startsWith("car-model/original/") && !path.contains("..") && !path.contains("\\");
    }

    /**
     * 数据库字段类型为 JSON，且 App 端按字符串数组解析。这里在入库前统一校验并序列化，
     * 避免非法 JSON 或对象结构直到数据库执行阶段才暴露为难以理解的 SQL 异常。
     */
    private String normalizeFeatures(String features) {
        String normalized = trimToNull(features);
        if (normalized == null) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(normalized);
            if (!root.isArray()) {
                throw new ServiceException("亮点配置必须是字符串数组");
            }
            for (JsonNode item : root) {
                if (!item.isTextual()) {
                    throw new ServiceException("亮点配置中的每一项都必须是文字");
                }
            }
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new ServiceException("亮点配置格式不合法");
        }
    }

    /**
     * 标准整车参数保存为统一单位的非负数值；自定义参数保存为 value/unit 对象，
     * 让后台可以扩展参数名称、内容和单位，同时保持 App 端 Map 结构兼容。
     */
    private String normalizeSpecifications(String specificationsJson) {
        String normalized = trimToNull(specificationsJson);
        if (normalized == null) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(normalized);
            if (!root.isObject() || root.size() > 50) {
                throw new ServiceException("整车参数必须是 JSON 对象且不能超过50项");
            }
            Iterator<String> fields = root.fieldNames();
            while (fields.hasNext()) {
                String field = fields.next();
                JsonNode value = root.get(field);
                if (field == null || field.trim().isEmpty() || value == null) {
                    throw new ServiceException("整车参数名称和内容不能为空");
                }
                if (SPECIFICATION_KEYS.contains(field)) {
                    if (!value.isNumber() || value.decimalValue().signum() < 0) {
                        throw new ServiceException("标准整车参数必须是非负数值");
                    }
                    continue;
                }
                if (!value.isObject() || !value.has("value") || !value.has("unit")
                    || value.get("value").isNull() || value.get("unit").isNull()
                    || !StringUtils.hasText(value.get("unit").asText())
                    || !StringUtils.hasText(value.get("value").asText())) {
                    throw new ServiceException("自定义整车参数必须填写名称、内容和单位");
                }
            }
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("整车参数必须是合法 JSON 对象");
        }
    }

    private void clearDefaultVariant(Long modelId, Long excludeId) {
        LambdaQueryWrapper<CarVariant> queryWrapper = new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .eq(CarVariant::getIsDefault, true);
        if (excludeId != null) {
            queryWrapper.ne(CarVariant::getId, excludeId);
        }
        List<CarVariant> currentDefaults = list(queryWrapper);
        for (CarVariant currentDefault : currentDefaults) {
            currentDefault.setIsDefault(Boolean.FALSE);
            updateById(currentDefault);
        }
    }

    private void ensureDefaultVariant(Long modelId) {
        long defaultCount = count(new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .eq(CarVariant::getIsDefault, true));
        if (defaultCount == 0) {
            assignDefaultVariant(modelId, null);
        }
    }

    private void assignDefaultVariant(Long modelId, Long excludeId) {
        LambdaQueryWrapper<CarVariant> queryWrapper = new LambdaQueryWrapper<CarVariant>()
            .eq(CarVariant::getModelId, modelId)
            .orderByAsc(CarVariant::getPriceCents)
            .orderByAsc(CarVariant::getId)
            .last("limit 1");
        if (excludeId != null) {
            queryWrapper.ne(CarVariant::getId, excludeId);
        }
        CarVariant nextDefault = getOne(queryWrapper);
        if (nextDefault == null && excludeId != null) {
            nextDefault = getById(excludeId);
        }
        if (nextDefault != null) {
            nextDefault.setIsDefault(Boolean.TRUE);
            nextDefault.setUpdateBy(SecurityUtils.getUsername());
            updateById(nextDefault);
        }
    }
}
