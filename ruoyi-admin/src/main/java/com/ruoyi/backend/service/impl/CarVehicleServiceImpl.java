package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarVehicle;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.dto.CarVehicleAdminQueryDTO;
import com.ruoyi.backend.entity.dto.CarVehicleAdminSaveDTO;
import com.ruoyi.backend.entity.vo.CarAvailableStoreVo;
import com.ruoyi.backend.entity.vo.CarPickupStoreVo;
import com.ruoyi.backend.entity.vo.CarPurchaseOptionsVo;
import com.ruoyi.backend.entity.vo.CarVehicleAdminVo;
import com.ruoyi.backend.enums.CarVehicleInventoryStatus;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.backend.service.ICarVehicleService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Objects;
import java.util.Arrays;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CarVehicleServiceImpl extends ServiceImpl<CarVehicleMapper, CarVehicle> implements ICarVehicleService {

    private final ICarVariantService carVariantService;
    private final IDistStoreService distStoreService;

    @Override
    public List<CarAvailableStoreVo> listAvailableStores(Long modelId, Long variantId) {
        CarPurchaseOptionsVo options = getPurchaseOptions(modelId, variantId);
        String legacyColors = String.join("、", options.getAvailableColors());
        int legacyCount = options.getGlobalAvailableCount() > Integer.MAX_VALUE
            ? Integer.MAX_VALUE : options.getGlobalAvailableCount().intValue();
        // 旧接口保留列表结构，但库存数量和颜色已经是全国口径；VIN 在后续配车时才确定。
        return options.getStores().stream().map(store -> {
            CarAvailableStoreVo legacy = new CarAvailableStoreVo();
            legacy.setStoreId(store.getStoreId());
            legacy.setStoreName(store.getStoreName());
            legacy.setLocation(store.getLocation());
            legacy.setAvailableCount(legacyCount);
            legacy.setVehicleColors(legacyColors);
            legacy.setColorVinMap(null);
            return legacy;
        }).collect(Collectors.toList());
    }

    @Override
    public CarPurchaseOptionsVo getPurchaseOptions(Long modelId, Long variantId) {
        return getPurchaseOptions(modelId, variantId, null);
    }

    @Override
    public CarPurchaseOptionsVo getPurchaseOptions(Long modelId, Long variantId, Long storeId) {
        Long resolvedVariantId = resolveVariantId(modelId, variantId);
        CarPurchaseOptionsVo options = new CarPurchaseOptionsVo();
        options.setVariantId(resolvedVariantId);
        options.setGlobalAvailableCount(storeId == null
            ? baseMapper.countGlobalAvailableByVariantId(resolvedVariantId)
            : baseMapper.countStoreAvailableByVariantId(resolvedVariantId, storeId));
        options.setAvailableColors(storeId == null
            ? baseMapper.selectGlobalAvailableColors(resolvedVariantId)
            : baseMapper.selectStoreAvailableColors(resolvedVariantId, storeId));
        options.setStores(distStoreService.listNationalSalesStores().stream()
            .filter(store -> storeId == null || Objects.equals(store.getId(), storeId))
            .map(store -> {
            CarPickupStoreVo item = new CarPickupStoreVo();
            item.setStoreId(store.getId());
            item.setStoreName(store.getStoreName());
            item.setLocation(store.getLocation());
            return item;
        }).collect(Collectors.toList()));
        if (storeId != null && options.getStores().isEmpty()) {
            throw new ServiceException("免费车核销门店当前不可承接购车订单");
        }
        return options;
    }

    @Override
    public IPage<CarVehicleAdminVo> listAdminPage(CarVehicleAdminQueryDTO queryDTO) {
        int pageNum = PageUtils.normalizePageNum(queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 100);
        return baseMapper.selectAdminPage(new Page<>(pageNum, pageSize), queryDTO);
    }

    @Override
    public CarVehicleAdminVo getAdminInfoById(Long id) {
        CarVehicleAdminVo vehicle = baseMapper.selectAdminInfoById(id);
        if (vehicle == null) {
            throw new ServiceException("实车库存不存在");
        }
        return vehicle;
    }

    @Override
    public void addCarVehicle(CarVehicleAdminSaveDTO saveDTO) {
        addCarVehicle(toEntity(saveDTO));
    }

    @Override
    public void editCarVehicle(CarVehicleAdminSaveDTO saveDTO) {
        editCarVehicle(toEntity(saveDTO));
    }

    private CarVehicle toEntity(CarVehicleAdminSaveDTO saveDTO) {
        CarVehicle vehicle = new CarVehicle();
        BeanUtils.copyProperties(saveDTO, vehicle);
        vehicle.setInventoryStatus(resolveManualInventoryStatus(saveDTO.getInventoryStatus()));
        return vehicle;
    }

    @Override
    public void addCarVehicle(CarVehicle carVehicle) {
        normalizeAndValidate(carVehicle, false);
        carVehicle.setCreateBy(SecurityUtils.getUsername());
        if (!save(carVehicle)) {
            throw new ServiceException("新增实车库存失败");
        }
    }

    @Override
    public void editCarVehicle(CarVehicle carVehicle) {
        if (carVehicle.getId() == null) {
            throw new ServiceException("实车库存ID不能为空");
        }
        CarVehicle existing = getById(carVehicle.getId());
        if (existing == null) {
            throw new ServiceException("实车库存不存在");
        }
        if (isSystemControlled(existing.getInventoryStatus())) {
            throw new ServiceException("锁定、已售或已交付车辆必须通过订单流程变更，不能在库存后台直接修改");
        }
        normalizeAndValidate(carVehicle, true);
        carVehicle.setLockedOrderId(existing.getLockedOrderId());
        carVehicle.setLockedTime(existing.getLockedTime());
        carVehicle.setSoldTime(existing.getSoldTime());
        carVehicle.setDeliveredTime(existing.getDeliveredTime());
        carVehicle.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(carVehicle)) {
            throw new ServiceException("修改实车库存失败");
        }
    }

    @Override
    public void removeCarVehicles(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择要删除的实车库存");
        }
        List<CarVehicle> vehicles = listByIds(Arrays.asList(ids));
        if (vehicles.size() != ids.length) {
            throw new ServiceException("部分实车库存不存在");
        }
        if (vehicles.stream().anyMatch(item -> isSystemControlled(item.getInventoryStatus()))) {
            throw new ServiceException("锁定、已售或已交付车辆不能删除");
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除实车库存失败");
        }
    }

    private Long resolveVariantId(Long modelId, Long variantId) {
        if (variantId != null) {
            CarVariant variant = carVariantService.getById(variantId);
            if (variant == null) {
                throw new ServiceException("车型配置不存在");
            }
            if (modelId != null && !Objects.equals(modelId, variant.getModelId())) {
                throw new ServiceException("车型与配置不匹配");
            }
            return variantId;
        }

        if (modelId == null) {
            throw new ServiceException("请选择车型或配置");
        }

        List<CarVariant> variants = carVariantService.listByModelId(modelId);
        if (CollectionUtils.isEmpty(variants)) {
            throw new ServiceException("当前车型暂无可售配置");
        }
        return variants.get(0).getId();
    }

    /**
     * 实车库存只允许车源部维护可售和不可售两种人工状态。订单链路的锁车、售出、交付
     * 是交易事实，后台若可手工覆盖会造成订单与实车状态不一致。
     */
    private void normalizeAndValidate(CarVehicle vehicle, boolean editing) {
        vehicle.setVin(trimToNull(vehicle.getVin()));
        vehicle.setVehicleColor(trimToNull(vehicle.getVehicleColor()));
        vehicle.setRemark(trimToNull(vehicle.getRemark()));
        if (vehicle.getVariantId() == null || carVariantService.getById(vehicle.getVariantId()) == null) {
            throw new ServiceException("所属车型版本不存在");
        }
        if (vehicle.getVehicleColor() == null) {
            throw new ServiceException("车辆颜色不能为空");
        }
        if (vehicle.getStoreId() != null) {
            DistStore store = distStoreService.getById(vehicle.getStoreId());
            if (store == null) {
                throw new ServiceException("所属门店不存在");
            }
        }
        CarVehicleInventoryStatus status = resolveManualInventoryStatus(vehicle.getInventoryStatus());
        if (vehicle.getVin() != null) {
            boolean duplicatedVin = lambdaQuery().eq(CarVehicle::getVin, vehicle.getVin())
                    .ne(editing, CarVehicle::getId, vehicle.getId()).exists();
            if (duplicatedVin) {
                throw new ServiceException("VIN码已存在");
            }
        }
        vehicle.setInventoryStatus(status);
    }

    private CarVehicleInventoryStatus resolveManualInventoryStatus(CarVehicleInventoryStatus status) {
        if (status != CarVehicleInventoryStatus.AVAILABLE && status != CarVehicleInventoryStatus.UNAVAILABLE) {
            throw new ServiceException("库存后台仅允许设置可售或不可售状态");
        }
        return status;
    }

    private CarVehicleInventoryStatus resolveManualInventoryStatus(String statusCode) {
        for (CarVehicleInventoryStatus status : CarVehicleInventoryStatus.values()) {
            if (status.getCode().equals(statusCode)) {
                return resolveManualInventoryStatus(status);
            }
        }
        throw new ServiceException("库存状态不合法");
    }

    private boolean isSystemControlled(CarVehicleInventoryStatus status) {
        return status == CarVehicleInventoryStatus.RESERVED
                || status == CarVehicleInventoryStatus.LOCKED
                || status == CarVehicleInventoryStatus.SOLD
                || status == CarVehicleInventoryStatus.DELIVERED;
    }

}
