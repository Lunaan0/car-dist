package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarGift;
import com.ruoyi.backend.entity.domain.CarOrderGift;
import com.ruoyi.backend.entity.dto.CarGiftQueryDTO;
import com.ruoyi.backend.entity.dto.CarGiftSaveDTO;
import com.ruoyi.backend.entity.vo.CarGiftOptionVO;
import com.ruoyi.backend.mapper.CarGiftMapper;
import com.ruoyi.backend.mapper.CarOrderGiftMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;

/** 礼品库维护服务。 */
@Service
@RequiredArgsConstructor
public class CarGiftService {

    public static final String STATUS_ENABLED = "enabled";
    public static final String STATUS_DISABLED = "disabled";

    private final CarGiftMapper carGiftMapper;
    private final CarOrderGiftMapper carOrderGiftMapper;

    public IPage<CarGift> listPage(CarGiftQueryDTO queryDTO) {
        CarGiftQueryDTO query = queryDTO == null ? new CarGiftQueryDTO() : queryDTO;
        Page<CarGift> page = new Page<>(PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100));
        return carGiftMapper.selectPage(page, new LambdaQueryWrapper<CarGift>()
            .like(StringUtils.hasText(query.getGiftName()), CarGift::getGiftName, trimToNull(query.getGiftName()))
            .like(StringUtils.hasText(query.getCategoryName()), CarGift::getCategoryName,
                trimToNull(query.getCategoryName()))
            .eq(StringUtils.hasText(query.getStatus()), CarGift::getStatus, trimToNull(query.getStatus()))
            .orderByAsc(CarGift::getSortOrder)
            .orderByDesc(CarGift::getCreateTime)
            .orderByDesc(CarGift::getId));
    }

    public CarGift getInfo(Long id) {
        CarGift gift = carGiftMapper.selectById(id);
        if (gift == null) {
            throw new ServiceException("礼品不存在");
        }
        return gift;
    }

    public List<CarGiftOptionVO> listEnabledOptions() {
        return carGiftMapper.selectList(new LambdaQueryWrapper<CarGift>()
                .eq(CarGift::getStatus, STATUS_ENABLED)
                .orderByAsc(CarGift::getSortOrder)
                .orderByAsc(CarGift::getGiftName)
                .orderByAsc(CarGift::getId))
            .stream()
            .map(this::toOption)
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void add(CarGiftSaveDTO saveDTO) {
        CarGift gift = toEntity(saveDTO);
        gift.setId(null);
        gift.setCreateBy(SecurityUtils.getUsername());
        if (carGiftMapper.insert(gift) != 1) {
            throw new ServiceException("新增礼品失败");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void edit(CarGiftSaveDTO saveDTO) {
        if (saveDTO.getId() == null || carGiftMapper.selectByIdForUpdate(saveDTO.getId()) == null) {
            throw new ServiceException("礼品不存在");
        }
        CarGift gift = toEntity(saveDTO);
        gift.setUpdateBy(SecurityUtils.getUsername());
        if (carGiftMapper.updateById(gift) != 1) {
            throw new ServiceException("修改礼品失败，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long[] ids) {
        if (ids == null || ids.length == 0 || Arrays.stream(ids).anyMatch(id -> id == null)) {
            throw new ServiceException("请选择要删除的礼品");
        }
        // 固定锁顺序，避免两个反向批量删除请求分别持有部分礼品行后互相等待。
        List<Long> giftIds = Arrays.stream(ids).distinct().sorted().toList();
        for (Long giftId : giftIds) {
            if (carGiftMapper.selectByIdForUpdate(giftId) == null) {
                throw new ServiceException("部分礼品不存在或已被删除，请刷新后重试");
            }
        }
        Long referenced = carOrderGiftMapper.selectCount(new LambdaQueryWrapper<CarOrderGift>()
            .in(CarOrderGift::getGiftId, giftIds));
        if (referenced != null && referenced > 0) {
            throw new ServiceException("选中的礼品已被订单引用，不能删除，请改为停用");
        }
        if (carGiftMapper.deleteBatchIds(giftIds) != giftIds.size()) {
            throw new ServiceException("部分礼品不存在或已被删除，请刷新后重试");
        }
    }

    private CarGift toEntity(CarGiftSaveDTO saveDTO) {
        CarGift gift = new CarGift();
        BeanUtils.copyProperties(saveDTO, gift);
        gift.setGiftName(requireText(saveDTO.getGiftName(), "礼品名称不能为空"));
        gift.setCategoryName(trimToNull(saveDTO.getCategoryName()));
        gift.setImageUrl(trimToNull(saveDTO.getImageUrl()));
        gift.setSpecification(trimToNull(saveDTO.getSpecification()));
        gift.setUnit(requireText(saveDTO.getUnit(), "计量单位不能为空"));
        if (saveDTO.getReferencePriceCents() != null && saveDTO.getReferencePriceCents() < 0) {
            throw new ServiceException("参考价不能小于0");
        }
        gift.setStatus(normalizeStatus(saveDTO.getStatus()));
        if (saveDTO.getSortOrder() != null && (saveDTO.getSortOrder() < 0 || saveDTO.getSortOrder() > 32767)) {
            throw new ServiceException("排序必须在0到32767之间");
        }
        gift.setSortOrder(saveDTO.getSortOrder() == null ? 0 : saveDTO.getSortOrder());
        gift.setRemark(trimToNull(saveDTO.getRemark()));
        return gift;
    }

    private CarGiftOptionVO toOption(CarGift gift) {
        CarGiftOptionVO option = new CarGiftOptionVO();
        BeanUtils.copyProperties(gift, option);
        return option;
    }

    private String normalizeStatus(String status) {
        String normalized = trimToNull(status);
        if (normalized == null) {
            return STATUS_ENABLED;
        }
        if (!STATUS_ENABLED.equals(normalized) && !STATUS_DISABLED.equals(normalized)) {
            throw new ServiceException("礼品状态不合法");
        }
        return normalized;
    }

    private String requireText(String value, String message) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            throw new ServiceException(message);
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
