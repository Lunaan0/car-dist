package com.ruoyi.backend.service.impl;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CarSalePackageSaveDTO;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.vo.CarSalePackageVo;
import com.ruoyi.backend.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVariantOptionVo;
import com.ruoyi.backend.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.backend.mapper.CarSalePackageMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.service.ICarSalePackageService;
import com.ruoyi.backend.service.ICarVariantService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;

/** 车型销售套餐维护与下单时有效性校验。 */
@Service
@RequiredArgsConstructor
public class CarSalePackageServiceImpl extends ServiceImpl<CarSalePackageMapper, CarSalePackage>
        implements ICarSalePackageService {

    private final ICarVariantService carVariantService;
    private final ObjectMapper objectMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;

    @Override
    public void addCarSalePackage(CarSalePackageSaveDTO saveDTO) {
        addCarSalePackage(toEntity(saveDTO));
    }

    @Override
    public void editCarSalePackage(CarSalePackageSaveDTO saveDTO) {
        editCarSalePackage(toEntity(saveDTO));
    }

    private CarSalePackage toEntity(CarSalePackageSaveDTO saveDTO) {
        CarSalePackage salePackage = new CarSalePackage();
        BeanUtils.copyProperties(saveDTO, salePackage);
        return salePackage;
    }

    @Override
    public List<CarSalePackageVo> listByVariantId(Long variantId, boolean onlyActive) {
        LambdaQueryWrapper<CarSalePackage> query = new LambdaQueryWrapper<CarSalePackage>()
            .eq(CarSalePackage::getVariantId, variantId)
            .eq(onlyActive, CarSalePackage::getIsActive, true)
            .orderByAsc(CarSalePackage::getSortOrder)
            .orderByAsc(CarSalePackage::getId);
        return list(query).stream().map(this::toVo).toList();
    }

    @Override
    public IPage<CarSalePackageAdminVo> listAdminPage(CarSalePackageAdminQueryDTO queryDTO) {
        int pageNum = PageUtils.normalizePageNum(queryDTO.getPageNum());
        int pageSize = PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 100);
        IPage<CarSalePackageAdminVo> result = baseMapper.selectAdminPage(new Page<>(pageNum, pageSize), queryDTO);
        result.getRecords().forEach(item -> item.setPackageContent(parseContent(item.getPackageContentJson())));
        return result;
    }

    @Override
    public List<CarSalePackageVariantOptionVo> listVariantOptions() {
        return baseMapper.selectVariantOptions();
    }

    @Override
    public CarSalePackage getAvailablePackage(Long packageId, Long variantId) {
        CarSalePackage salePackage = getById(packageId);
        if (salePackage == null || !Boolean.TRUE.equals(salePackage.getIsActive())
                || !salePackage.getVariantId().equals(variantId)) {
            throw new ServiceException("所选套餐不存在、已下架或不属于当前车型版本");
        }
        return salePackage;
    }

    @Override
    public void addCarSalePackage(CarSalePackage salePackage) {
        normalizeAndValidate(salePackage);
        if (salePackage.getIsActive() == null) salePackage.setIsActive(Boolean.TRUE);
        if (salePackage.getSortOrder() == null) salePackage.setSortOrder(0);
        salePackage.setCreateBy(SecurityUtils.getUsername());
        if (!save(salePackage)) throw new ServiceException("新增销售套餐失败");
    }

    @Override
    public void editCarSalePackage(CarSalePackage salePackage) {
        if (salePackage.getId() == null || getById(salePackage.getId()) == null) {
            throw new ServiceException("销售套餐不存在");
        }
        normalizeAndValidate(salePackage);
        salePackage.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(salePackage)) throw new ServiceException("修改销售套餐失败");
    }

    @Override
    public void removeCarSalePackages(Long[] ids) {
        if (ids == null || ids.length == 0) throw new ServiceException("请选择要删除的销售套餐");
        Long orderCount = carOrderInfoMapper.selectCount(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getPackageId, Arrays.asList(ids)));
        if (orderCount != null && orderCount > 0) {
            throw new ServiceException("销售套餐已被历史订单使用，不能删除");
        }
        if (!removeByIds(Arrays.asList(ids))) throw new ServiceException("删除销售套餐失败");
    }

    private void normalizeAndValidate(CarSalePackage salePackage) {
        if (salePackage.getVariantId() == null || carVariantService.getById(salePackage.getVariantId()) == null) {
            throw new ServiceException("所属车型版本不存在");
        }
        salePackage.setPackageName(trimToNull(salePackage.getPackageName()));
        salePackage.setDescription(trimToNull(salePackage.getDescription()));
        salePackage.setRemark(trimToNull(salePackage.getRemark()));
        if (salePackage.getPackageName() == null) throw new ServiceException("套餐名称不能为空");
        if (salePackage.getPriceAdjustmentCents() == null) throw new ServiceException("套餐金额调整不能为空");
        salePackage.setPackageContent(normalizeContent(salePackage.getPackageContent()));
        boolean duplicate = lambdaQuery().eq(CarSalePackage::getVariantId, salePackage.getVariantId())
            .eq(CarSalePackage::getPackageName, salePackage.getPackageName())
            .ne(salePackage.getId() != null, CarSalePackage::getId, salePackage.getId()).exists();
        if (duplicate) throw new ServiceException("同一车型版本下套餐名称已存在");
    }

    private String normalizeContent(String content) {
        if (!StringUtils.hasText(content)) return null;
        try {
            JsonNode root = objectMapper.readTree(content.trim());
            if (!root.isArray()) {
                throw new ServiceException("套餐内容必须是字符串数组");
            }
            for (JsonNode item : root) {
                if (!item.isTextual()) {
                    throw new ServiceException("套餐内容必须是字符串数组");
                }
            }
            return objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("套餐内容格式不合法");
        }
    }

    private CarSalePackageVo toVo(CarSalePackage source) {
        CarSalePackageVo target = new CarSalePackageVo();
        BeanUtils.copyProperties(source, target);
        target.setPackageContent(parseContent(source.getPackageContent()));
        return target;
    }

    private List<String> parseContent(String content) {
        try {
            return content == null ? List.of()
                : objectMapper.readValue(content, objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (JsonProcessingException exception) {
            return List.of();
        }
    }

}
