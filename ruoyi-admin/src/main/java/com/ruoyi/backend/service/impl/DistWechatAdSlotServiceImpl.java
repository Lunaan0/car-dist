package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistWechatAdSlot;
import com.ruoyi.backend.entity.dto.DistWechatAdSlotSaveDTO;
import com.ruoyi.backend.entity.dto.AppWechatAdRuntimeReportDTO;
import com.ruoyi.backend.entity.vo.AppWechatAdSlotVO;
import com.ruoyi.backend.entity.vo.DistWechatAdSlotVO;
import com.ruoyi.backend.mapper.DistWechatAdSlotMapper;
import com.ruoyi.backend.service.IDistWechatAdSlotService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

/** 微信小程序流量主广告位服务实现。 */
@Service
@RequiredArgsConstructor
public class DistWechatAdSlotServiceImpl extends ServiceImpl<DistWechatAdSlotMapper, DistWechatAdSlot>
    implements IDistWechatAdSlotService {

    private static final String COMPONENT_AD = "ad";
    private static final String COMPONENT_AD_CUSTOM = "ad-custom";
    private static final String STATUS_ENABLED = "0";
    private static final String HOME_BANNER = "HOME_BANNER";
    private static final Map<String, String> BUILT_IN_SLOT_PAGES = Map.of(HOME_BANNER, "owner_home");
    private static final String WECHAT_UNIT_ID_PATTERN = "adunit-[0-9a-fA-F]{16}";

    @Override
    public IPage<DistWechatAdSlotVO> listPage(Integer pageNum, Integer pageSize, String slotCode, String status) {
        validateOptionalStatus(status);
        int normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 100);
        return page(new Page<>(normalizedPageNum, normalizedPageSize), new LambdaQueryWrapper<DistWechatAdSlot>()
            .like(StringUtils.isNotEmpty(slotCode), DistWechatAdSlot::getSlotCode, StringUtils.trim(slotCode))
            .eq(StringUtils.isNotEmpty(status), DistWechatAdSlot::getStatus, status)
            .orderByAsc(DistWechatAdSlot::getSlotCode)
            .orderByDesc(DistWechatAdSlot::getId)).convert(this::toManageView);
    }

    @Override
    public DistWechatAdSlotVO getDetail(Long id) {
        return toManageView(requireSlot(id));
    }

    @Override
    public void addSlot(DistWechatAdSlotSaveDTO saveDTO) {
        DistWechatAdSlot slot = new DistWechatAdSlot();
        fillSlot(slot, saveDTO, true);
        try {
            save(slot);
        } catch (DuplicateKeyException exception) {
            throw new ServiceException("广告位代码已存在");
        }
    }

    @Override
    public void updateSlot(DistWechatAdSlotSaveDTO saveDTO) {
        if (saveDTO.getId() == null) {
            throw new ServiceException("编辑广告位时广告位ID不能为空");
        }
        DistWechatAdSlot slot = requireSlot(saveDTO.getId());
        if (!slot.getSlotCode().equals(normalizeSlotCode(saveDTO.getSlotCode()))) {
            // 客户端可以绕过管理界面构造请求，不能通过改名把内置广告位变成可删除的普通记录。
            throw new ServiceException("广告位代码创建后不能修改");
        }
        fillSlot(slot, saveDTO, false);
        try {
            updateById(slot);
        } catch (DuplicateKeyException exception) {
            throw new ServiceException("广告位代码已存在");
        }
    }

    @Override
    public void removeSlots(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择需要删除的广告位");
        }
        for (Long id : ids) {
            DistWechatAdSlot slot = requireSlot(id);
            if (BUILT_IN_SLOT_PAGES.containsKey(slot.getSlotCode())) {
                // 内置广告位承担固定页面协议，删除会让客户端在下一次刷新后永久丢失配置。
                throw new ServiceException("内置广告位不能删除，请通过停用功能停止投放");
            }
        }
        removeByIds(java.util.List.of(ids));
    }

    @Override
    public AppWechatAdSlotVO getEnabledForApp(String slotCode) {
        String normalizedSlotCode = normalizeSlotCode(slotCode);
        DistWechatAdSlot slot = getOne(new LambdaQueryWrapper<DistWechatAdSlot>()
            .eq(DistWechatAdSlot::getSlotCode, normalizedSlotCode)
            .eq(DistWechatAdSlot::getStatus, STATUS_ENABLED)
            .last("limit 1"));
        if (slot == null) {
            return null;
        }
        AppWechatAdSlotVO view = new AppWechatAdSlotVO();
        view.setSlotCode(slot.getSlotCode());
        view.setComponentType(slot.getComponentType());
        view.setUnitId(slot.getUnitId());
        view.setAdType(slot.getAdType());
        view.setAdIntervals(slot.getAdIntervals());
        // 最低基础库由组件能力推导，避免运营人员填写与微信官方能力不一致的版本号。
        view.setMinBaseLibrary(resolveMinBaseLibrary(slot));
        return view;
    }

    @Override
    public void reportRuntimeStatus(String slotCode, AppWechatAdRuntimeReportDTO reportDTO) {
        DistWechatAdSlot slot = getOne(new LambdaQueryWrapper<DistWechatAdSlot>()
            .eq(DistWechatAdSlot::getSlotCode, normalizeSlotCode(slotCode))
            .eq(DistWechatAdSlot::getStatus, STATUS_ENABLED)
            .last("limit 1"));
        if (slot == null) {
            // 停用、删除或过期配置上报不应把广告位重新暴露给客户端，也不制造错误记录。
            return;
        }
        boolean loaded = "LOAD".equals(reportDTO.getRuntimeStatus());
        slot.setLastRuntimeStatus(reportDTO.getRuntimeStatus());
        slot.setLastErrorCode(loaded ? null : StringUtils.trim(reportDTO.getErrorCode()));
        slot.setLastErrorMessage(loaded ? null : StringUtils.trim(reportDTO.getErrorMessage()));
        slot.setLastRuntimeTime(LocalDateTime.now());
        updateById(slot);
    }

    private void fillSlot(DistWechatAdSlot slot, DistWechatAdSlotSaveDTO saveDTO, boolean creating) {
        String componentType = normalizeComponentType(saveDTO.getComponentType());
        String status = StringUtils.trim(saveDTO.getStatus());
        validateOptionalStatus(status);
        String unitId = StringUtils.trim(saveDTO.getUnitId());
        validateUnitId(unitId, status);
        String adType = normalizeAdType(componentType, saveDTO.getAdType());
        validateBuiltInSlotPage(saveDTO.getSlotCode(), saveDTO.getPageCode());
        slot.setSlotCode(normalizeSlotCode(saveDTO.getSlotCode()));
        slot.setSlotName(StringUtils.trim(saveDTO.getSlotName()));
        slot.setPageCode(StringUtils.trim(saveDTO.getPageCode()));
        slot.setComponentType(componentType);
        slot.setUnitId(unitId);
        slot.setAdType(adType);
        slot.setAdIntervals(saveDTO.getAdIntervals());
        slot.setStatus(status);
        slot.setRemark(StringUtils.trim(saveDTO.getRemark()));
        if (creating) {
            slot.setCreateBy(SecurityUtils.getUsername());
        } else {
            slot.setUpdateBy(SecurityUtils.getUsername());
        }
    }

    private String normalizeComponentType(String componentType) {
        String normalized = StringUtils.trim(componentType);
        if (COMPONENT_AD.equals(normalized) || COMPONENT_AD_CUSTOM.equals(normalized)) {
            return normalized;
        }
        throw new ServiceException("组件类型仅支持ad或ad-custom");
    }

    private String normalizeAdType(String componentType, String adType) {
        String normalized = StringUtils.trim(adType);
        if (COMPONENT_AD_CUSTOM.equals(componentType)) {
            if (StringUtils.isNotEmpty(normalized)) {
                throw new ServiceException("ad-custom组件不能设置广告样式");
            }
            return null;
        }
        if ("banner".equals(normalized) || "video".equals(normalized) || "grid".equals(normalized)) {
            return normalized;
        }
        throw new ServiceException("ad组件广告样式仅支持banner、video或grid");
    }

    private String normalizeSlotCode(String slotCode) {
        String normalized = StringUtils.trim(slotCode);
        if (StringUtils.isEmpty(normalized) || !normalized.matches("[A-Z][A-Z0-9_]{0,63}")) {
            throw new ServiceException("广告位代码必须为大写字母开头的大写字母、数字或下划线");
        }
        return normalized;
    }

    private void validateOptionalStatus(String status) {
        if (!STATUS_ENABLED.equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态仅支持0启用或1停用");
        }
    }

    private void validateUnitId(String unitId, String status) {
        // 初始化脚本会写入停用的“待配置”占位值，只有启用时才要求真实广告单元格式，
        // 这样既能安全发布表结构，又能阻止占位值或其他小程序的非广告位字符串进入运行态接口。
        if (STATUS_ENABLED.equals(status) && !unitId.matches(WECHAT_UNIT_ID_PATTERN)) {
            throw new ServiceException("启用广告位前请填写当前小程序的真实微信广告单元ID");
        }
    }

    private void validateBuiltInSlotPage(String slotCode, String pageCode) {
        String expectedPageCode = BUILT_IN_SLOT_PAGES.get(normalizeSlotCode(slotCode));
        if (expectedPageCode != null && !expectedPageCode.equals(StringUtils.trim(pageCode))) {
            throw new ServiceException("内置广告位" + slotCode + "必须绑定页面" + expectedPageCode);
        }
    }

    private DistWechatAdSlot requireSlot(Long id) {
        DistWechatAdSlot slot = getById(id);
        if (slot == null) {
            throw new ServiceException("广告位不存在");
        }
        return slot;
    }

    private DistWechatAdSlotVO toManageView(DistWechatAdSlot slot) {
        DistWechatAdSlotVO view = new DistWechatAdSlotVO();
        org.springframework.beans.BeanUtils.copyProperties(slot, view);
        return view;
    }

    private String resolveMinBaseLibrary(DistWechatAdSlot slot) {
        if (COMPONENT_AD_CUSTOM.equals(slot.getComponentType())) {
            return "2.10.4";
        }
        return "banner".equals(slot.getAdType()) ? "1.9.94" : "2.8.0";
    }
}
