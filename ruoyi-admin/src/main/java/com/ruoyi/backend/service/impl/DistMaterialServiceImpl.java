package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.backend.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.mapper.DistMaterialMapper;
import com.ruoyi.backend.service.IDistMaterialService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
public class DistMaterialServiceImpl extends ServiceImpl<DistMaterialMapper, DistMaterial> implements IDistMaterialService {

    private static final Pattern PRICE_PATTERN = Pattern.compile("(\\d+(\\.\\d+)?)\\s*元");

    @Override
    public IPage<DistMaterial> listPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(defaultPageNum(pageDTO.getPageNum()), defaultPageSize(pageDTO.getPageSize()));
        return page(page, buildAdminQueryWrapper(pageDTO));
    }

    @Override
    public List<DistMaterial> listByQuery(DistMaterialPageDTO pageDTO) {
        return list(buildAdminQueryWrapper(pageDTO));
    }

    @Override
    public void addMaterial(DistMaterial material) {
        normalizeMaterial(material);
        fillDefaultFields(material);
        validateMaterial(material, false);
        checkTitleUnique(material);
        material.setCreateBy(SecurityUtils.getUsername());
        if (!save(material)) {
            throw new ServiceException("新增营销素材失败");
        }
    }

    @Override
    public void editMaterial(DistMaterial material) {
        if (material.getId() == null) {
            throw new ServiceException("素材ID不能为空");
        }
        DistMaterial current = getById(material.getId());
        if (current == null) {
            throw new ServiceException("素材不存在");
        }
        normalizeMaterial(material);
        fillDefaultFields(material);
        validateMaterial(material, false);
        checkTitleUnique(material);
        material.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(material)) {
            throw new ServiceException("修改营销素材失败");
        }
    }

    @Override
    public void removeMaterial(Long[] ids) {
        List<DistMaterial> materials = listByIds(Arrays.asList(ids));
        boolean hasPublished = materials.stream().anyMatch(item -> "0".equals(item.getStatus()));
        if (hasPublished) {
            throw new ServiceException("存在已上架素材，请先下架后再删除");
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除营销素材失败");
        }
    }

    @Override
    public void auditMaterial(DistMaterialAuditDTO auditDTO) {
        DistMaterial material = requireMaterial(auditDTO.getId());
        if (!"1".equals(auditDTO.getAuditStatus()) && !"2".equals(auditDTO.getAuditStatus())) {
            throw new ServiceException("审核状态不合法");
        }
        if ("0".equals(material.getStatus()) && "2".equals(auditDTO.getAuditStatus())) {
            throw new ServiceException("已上架素材请先下架，再执行驳回");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, auditDTO.getId())
            .set(DistMaterial::getAuditStatus, auditDTO.getAuditStatus())
            .set(DistMaterial::getAuditBy, SecurityUtils.getUsername())
            .set(DistMaterial::getAuditTime, LocalDateTime.now())
            .set(DistMaterial::getAuditRemark, safeTrim(auditDTO.getAuditRemark()))
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        if ("2".equals(auditDTO.getAuditStatus()) && !"1".equals(material.getStatus())) {
            updateWrapper.set(DistMaterial::getStatus, "2");
        }
        if (!update(updateWrapper)) {
            throw new ServiceException("审核营销素材失败");
        }
    }

    @Override
    public void publishMaterial(DistMaterialPublishDTO publishDTO) {
        DistMaterial material = requireMaterial(publishDTO.getId());
        validatePublishWindow(publishDTO.getPublishStartTime(), publishDTO.getPublishEndTime());
        validateMaterial(material, true);
        if (!"1".equals(material.getAuditStatus())) {
            throw new ServiceException("素材审核通过后才能上架");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, publishDTO.getId())
            .set(DistMaterial::getStatus, "0")
            .set(DistMaterial::getPublishStartTime, publishDTO.getPublishStartTime())
            .set(DistMaterial::getPublishEndTime, publishDTO.getPublishEndTime())
            .set(DistMaterial::getPublishedBy, SecurityUtils.getUsername())
            .set(DistMaterial::getPublishedTime, LocalDateTime.now())
            .set(DistMaterial::getOfflineBy, "")
            .set(DistMaterial::getOfflineTime, null)
            .set(DistMaterial::getOfflineReason, null)
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        if (!update(updateWrapper)) {
            throw new ServiceException("上架营销素材失败");
        }
    }

    @Override
    public void offlineMaterial(DistMaterialOfflineDTO offlineDTO) {
        DistMaterial material = requireMaterial(offlineDTO.getId());
        if (!"0".equals(material.getStatus())) {
            throw new ServiceException("当前素材未上架，无需下架");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, offlineDTO.getId())
            .set(DistMaterial::getStatus, "1")
            .set(DistMaterial::getOfflineBy, SecurityUtils.getUsername())
            .set(DistMaterial::getOfflineTime, LocalDateTime.now())
            .set(DistMaterial::getOfflineReason, safeTrim(offlineDTO.getOfflineReason()))
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        if (!update(updateWrapper)) {
            throw new ServiceException("下架营销素材失败");
        }
    }

    @Override
    public IPage<DistMaterial> listAppPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(defaultPageNum(pageDTO.getPageNum()), defaultPageSize(pageDTO.getPageSize()));
        LambdaQueryWrapper<DistMaterial> queryWrapper = new LambdaQueryWrapper<>();
        MaterialType materialType = resolveMaterialTypeIfPresent(pageDTO.getMaterialType());
        queryWrapper.eq(DistMaterial::getStatus, "0");
        queryWrapper.eq(DistMaterial::getAuditStatus, "1");
        queryWrapper.eq(materialType != null, DistMaterial::getMaterialType, materialType);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCategoryName()), DistMaterial::getCategoryName, pageDTO.getCategoryName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTopicName()), DistMaterial::getTopicName, pageDTO.getTopicName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getApplicableModel()), DistMaterial::getApplicableModel, pageDTO.getApplicableModel());
        queryWrapper.and(StringUtils.isNotEmpty(pageDTO.getKeyword()), wrapper -> wrapper
            .like(DistMaterial::getTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getShareTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getFeatureTags, pageDTO.getKeyword()));
        LocalDateTime now = LocalDateTime.now();
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishStartTime).or().le(DistMaterial::getPublishStartTime, now));
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishEndTime).or().ge(DistMaterial::getPublishEndTime, now));
        queryWrapper.orderByAsc(DistMaterial::getSortOrder);
        queryWrapper.orderByDesc(DistMaterial::getPublishedTime);
        queryWrapper.orderByDesc(DistMaterial::getCreateTime);
        return page(page, queryWrapper);
    }

    @Override
    public DistMaterial getAppDetail(Long id) {
        DistMaterial material = getById(id);
        if (material == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        boolean validStatus = "0".equals(material.getStatus()) && "1".equals(material.getAuditStatus());
        boolean validStart = material.getPublishStartTime() == null || !material.getPublishStartTime().isAfter(now);
        boolean validEnd = material.getPublishEndTime() == null || !material.getPublishEndTime().isBefore(now);
        return validStatus && validStart && validEnd ? material : null;
    }

    private LambdaQueryWrapper<DistMaterial> buildAdminQueryWrapper(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = new LambdaQueryWrapper<>();
        MaterialType materialType = resolveMaterialTypeIfPresent(pageDTO.getMaterialType());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTitle()), DistMaterial::getTitle, pageDTO.getTitle());
        queryWrapper.eq(materialType != null, DistMaterial::getMaterialType, materialType);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCategoryName()), DistMaterial::getCategoryName, pageDTO.getCategoryName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTopicName()), DistMaterial::getTopicName, pageDTO.getTopicName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getApplicableModel()), DistMaterial::getApplicableModel, pageDTO.getApplicableModel());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getAuditStatus()), DistMaterial::getAuditStatus, pageDTO.getAuditStatus());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistMaterial::getStatus, pageDTO.getStatus());
        queryWrapper.orderByAsc(DistMaterial::getSortOrder);
        queryWrapper.orderByDesc(DistMaterial::getPublishedTime);
        queryWrapper.orderByDesc(DistMaterial::getCreateTime);
        return queryWrapper;
    }

    private void checkTitleUnique(DistMaterial material) {
        Long currentId = material.getId() == null ? -1L : material.getId();
        DistMaterial existing = getOne(new LambdaQueryWrapper<DistMaterial>()
            .eq(DistMaterial::getMaterialType, material.getMaterialType())
            .eq(DistMaterial::getTitle, material.getTitle())
            .ne(DistMaterial::getId, currentId)
            .last("limit 1"));
        if (existing != null) {
            throw new ServiceException("同类型下素材标题已存在，请调整后重试");
        }
    }

    private DistMaterial requireMaterial(Long id) {
        if (id == null) {
            throw new ServiceException("素材ID不能为空");
        }
        DistMaterial material = getById(id);
        if (material == null) {
            throw new ServiceException("素材不存在");
        }
        return material;
    }

    private MaterialType resolveMaterialTypeIfPresent(String code) {
        if (StringUtils.isEmpty(code)) {
            return null;
        }
        MaterialType materialType = MaterialType.getByCode(code);
        if (materialType == null) {
            throw new ServiceException("素材类型不合法");
        }
        return materialType;
    }

    private void fillDefaultFields(DistMaterial material) {
        if (material.getAllowPreview() == null) {
            material.setAllowPreview(CommonPowerStatus.ENABLED);
        }
        if (material.getAllowSave() == null) {
            material.setAllowSave(CommonPowerStatus.ENABLED);
        }
        if (material.getAllowShare() == null) {
            material.setAllowShare(CommonPowerStatus.ENABLED);
        }
        if (material.getAllowGenerate() == null) {
            material.setAllowGenerate(CommonPowerStatus.DISABLED);
        }
        if (StringUtils.isEmpty(material.getAuditStatus())) {
            material.setAuditStatus("0");
        }
        if (StringUtils.isEmpty(material.getStatus())) {
            material.setStatus("2");
        }
        if (material.getSortOrder() == null) {
            material.setSortOrder(0);
        }
        if (material.getAuditBy() == null) {
            material.setAuditBy("");
        }
        if (material.getPublishedBy() == null) {
            material.setPublishedBy("");
        }
        if (material.getOfflineBy() == null) {
            material.setOfflineBy("");
        }
    }

    private void normalizeMaterial(DistMaterial material) {
        material.setTitle(safeTrim(material.getTitle()));
        material.setSubTitle(safeTrim(material.getSubTitle()));
        material.setCategoryName(safeTrim(material.getCategoryName()));
        material.setTopicName(safeTrim(material.getTopicName()));
        material.setFeatureTags(safeTrim(material.getFeatureTags()));
        material.setApplicableModel(safeTrim(material.getApplicableModel()));
        material.setCoverUrl(safeTrim(material.getCoverUrl()));
        material.setContentUrl(safeTrim(material.getContentUrl()));
        material.setContentText(safeTrim(material.getContentText()));
        material.setShareTitle(safeTrim(material.getShareTitle()));
        material.setShareDesc(safeTrim(material.getShareDesc()));
        material.setShareText(safeTrim(material.getShareText()));
        material.setPricePolicy(safeTrim(material.getPricePolicy()));
        material.setComplianceNotice(safeTrim(material.getComplianceNotice()));
        material.setRemark(safeTrim(material.getRemark()));
    }

    private void validateMaterial(DistMaterial material, boolean publishScene) {
        if (StringUtils.isEmpty(material.getTitle())) {
            throw new ServiceException("素材标题不能为空");
        }
        if (material.getMaterialType() == null) {
            throw new ServiceException("素材类型不能为空");
        }
        if (material.getSortOrder() != null && material.getSortOrder() < 0) {
            throw new ServiceException("排序值不能小于0");
        }
        if (material.getFileSize() != null && material.getFileSize() < 0) {
            throw new ServiceException("文件大小不能小于0");
        }
        if (material.getVideoDuration() != null && material.getVideoDuration() < 0) {
            throw new ServiceException("视频时长不能小于0");
        }
        validatePublishWindow(material.getPublishStartTime(), material.getPublishEndTime());
        switch (material.getMaterialType()) {
            case POSTER -> validatePosterMaterial(material);
            case VIDEO -> validateVideoMaterial(material);
            case ARTICLE -> validateArticleMaterial(material);
            default -> throw new ServiceException("素材类型不支持");
        }
        boolean allowShare = isAllowed(material.getAllowShare());
        if (allowShare && StringUtils.isEmpty(material.getShareTitle())) {
            throw new ServiceException("允许分享时，分享标题不能为空");
        }
        if (allowShare && StringUtils.isEmpty(material.getShareText())) {
            throw new ServiceException("允许分享时，统一推广话术不能为空");
        }
        if ((publishScene || "0".equals(material.getStatus())) && StringUtils.isEmpty(material.getComplianceNotice())) {
            throw new ServiceException("素材上架前必须补充合规提示");
        }
        if (hasPriceRisk(material) && StringUtils.isEmpty(material.getPricePolicy())) {
            throw new ServiceException("素材文案涉及价格表述时，必须填写统一价格口径");
        }
    }

    private void validatePosterMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getCoverUrl())) {
            throw new ServiceException("海报封面图不能为空");
        }
        if (StringUtils.isEmpty(material.getContentUrl())) {
            throw new ServiceException("海报原图不能为空");
        }
    }

    private void validateVideoMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getCoverUrl())) {
            throw new ServiceException("短视频封面图不能为空");
        }
        if (StringUtils.isEmpty(material.getContentUrl())) {
            throw new ServiceException("短视频文件不能为空");
        }
    }

    private void validateArticleMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getContentText())) {
            throw new ServiceException("推广文案正文不能为空");
        }
    }

    private void validatePublishWindow(LocalDateTime publishStartTime, LocalDateTime publishEndTime) {
        if (publishStartTime != null && publishEndTime != null && publishStartTime.isAfter(publishEndTime)) {
            throw new ServiceException("上架开始时间不能晚于结束时间");
        }
    }

    private boolean hasPriceRisk(DistMaterial material) {
        String mergedText = String.join(" ",
            safeValue(material.getTitle()),
            safeValue(material.getSubTitle()),
            safeValue(material.getContentText()),
            safeValue(material.getShareTitle()),
            safeValue(material.getShareDesc()),
            safeValue(material.getShareText()));
        return mergedText.contains("价格")
            || mergedText.contains("底价")
            || mergedText.contains("优惠")
            || mergedText.contains("补贴")
            || mergedText.contains("返现")
            || mergedText.contains("直降")
            || mergedText.contains("立减")
            || mergedText.contains("裸车价")
            || mergedText.contains("到手价")
            || PRICE_PATTERN.matcher(mergedText).find();
    }

    private boolean isAllowed(CommonPowerStatus status) {
        return Objects.equals(CommonPowerStatus.ENABLED.getCode(), status == null ? null : status.getCode());
    }

    private int defaultPageNum(Integer pageNum) {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    private int defaultPageSize(Integer pageSize) {
        return pageSize == null || pageSize < 1 ? 10 : pageSize;
    }

    private String safeTrim(String value) {
        return value == null ? null : value.trim();
    }

    private String safeValue(String value) {
        return value == null ? "" : value;
    }
}
