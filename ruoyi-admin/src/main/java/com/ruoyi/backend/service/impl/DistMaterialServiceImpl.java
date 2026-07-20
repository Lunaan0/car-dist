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
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.util.JavaCvMediaUtil;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
public class DistMaterialServiceImpl extends ServiceImpl<DistMaterialMapper, DistMaterial> implements IDistMaterialService {

    private final ObjectStorageService objectStorageService;

    public DistMaterialServiceImpl(ObjectStorageService objectStorageService) {
        this.objectStorageService = objectStorageService;
    }

    private static final Pattern PRICE_PATTERN = Pattern.compile("(\\d+(\\.\\d+)?)\\s*元");

    /**
     * 后台素材分页查询，聚焦素材类型、审核状态、上架状态和主题标签等维度。
     */
    @Override
    public IPage<DistMaterial> listPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(defaultPageNum(pageDTO.getPageNum()), defaultPageSize(pageDTO.getPageSize()));
        return page(page, buildAdminQueryWrapper(pageDTO));
    }

    /**
     * 非分页查询复用后台筛选逻辑，保持导出和列表的口径一致。
     */
    @Override
    public List<DistMaterial> listByQuery(DistMaterialPageDTO pageDTO) {
        return list(buildAdminQueryWrapper(pageDTO));
    }

    /**
     * 新增素材时先归一化字段并补齐默认能力开关，再执行完整业务校验。
     */
    @Override
    public void addMaterial(DistMaterial material) {
        normalizeMaterial(material);
        fillDefaultFields(material);
        clearSubmittedMediaMetadata(material);
        validateMaterial(material, false);
        populateMediaMetadata(material);
        checkTitleUnique(material);
        material.setCreateBy(SecurityUtils.getUsername());
        if (!save(material)) {
            throw new ServiceException("新增营销素材失败");
        }
    }

    /**
     * 编辑素材沿用新增时的校验链路，但会先校验素材本身是否存在。
     */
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
        clearSubmittedMediaMetadata(material);
        validateMaterial(material, false);
        populateMediaMetadata(material);
        checkTitleUnique(material);
        material.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(material)) {
            throw new ServiceException("修改营销素材失败");
        }
    }

    /**
     * 已上架素材不允许直接删除，避免线上仍可见内容被后台硬删。
     */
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

    /**
     * 审核阶段只改动审核相关字段；驳回未上架素材时会顺手把状态恢复到草稿态。
     */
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
        // 审核驳回且当前并未上架时，回退到待编辑/待重新提交状态。
        if ("2".equals(auditDTO.getAuditStatus()) && !"1".equals(material.getStatus())) {
            updateWrapper.set(DistMaterial::getStatus, "2");
        }
        // 重新上架时要把上次下架痕迹清空，避免运营侧误读当前状态。
        if (!update(updateWrapper)) {
            throw new ServiceException("审核营销素材失败");
        }
    }

    /**
     * 上架前除了时间窗校验，还要再次确认素材内容完整且审核已通过。
     */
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

    /**
     * 下架只允许命中当前在线素材，并记录下架人和原因。
     */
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

    /**
     * App 端查询只返回审核通过且处于有效上架窗口内的素材。
     */
    @Override
    public IPage<DistMaterial> listAppPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(defaultPageNum(pageDTO.getPageNum()), defaultPageSize(pageDTO.getPageSize()));
        return page(page, buildAppQueryWrapper(pageDTO));
    }

    /**
     * 筛选项查询与列表共用完全相同的可见性条件，只选择专题、特质两列。
     * 不能通过后台查询入口取数，否则草稿、下架或已过期素材的筛选条件会泄露到业务员端。
     */
    @Override
    public List<DistMaterial> listAppFilterSource(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = buildAppQueryWrapper(pageDTO);
        queryWrapper.select(DistMaterial::getTopicName, DistMaterial::getFeatureTags);
        return list(queryWrapper);
    }

    private LambdaQueryWrapper<DistMaterial> buildAppQueryWrapper(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = new LambdaQueryWrapper<>();
        MaterialType materialType = resolveMaterialTypeIfPresent(pageDTO.getMaterialType());
        queryWrapper.eq(DistMaterial::getStatus, "0");
        queryWrapper.eq(DistMaterial::getAuditStatus, "1");
        queryWrapper.eq(materialType != null, DistMaterial::getMaterialType, materialType);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCategoryName()), DistMaterial::getCategoryName, pageDTO.getCategoryName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTopicName()), DistMaterial::getTopicName, pageDTO.getTopicName());
        // 标签以英文逗号拼接存储；FIND_IN_SET 通过参数绑定精确匹配，避免“SUV”命中“大型SUV”。
        queryWrapper.apply(StringUtils.isNotEmpty(pageDTO.getFeatureTag()), "FIND_IN_SET({0}, feature_tags)", pageDTO.getFeatureTag());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getApplicableModel()), DistMaterial::getApplicableModel, pageDTO.getApplicableModel());
        queryWrapper.and(StringUtils.isNotEmpty(pageDTO.getKeyword()), wrapper -> wrapper
            .like(DistMaterial::getTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getShareTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getFeatureTags, pageDTO.getKeyword()));
        LocalDateTime now = LocalDateTime.now();
        // 上架开始/结束时间都允许为空，空值表示对应边界不设限。
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishStartTime).or().le(DistMaterial::getPublishStartTime, now));
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishEndTime).or().ge(DistMaterial::getPublishEndTime, now));
        queryWrapper.orderByAsc(DistMaterial::getSortOrder);
        queryWrapper.orderByDesc(DistMaterial::getPublishedTime);
        queryWrapper.orderByDesc(DistMaterial::getCreateTime);
        return queryWrapper;
    }

    /**
     * App 明细在读取时再次校验素材是否仍然有效，避免列表和详情跨时刻状态不一致。
     */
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

    /**
     * 后台查询支持按素材基础属性、审核态和上架态做组合筛选。
     */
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

    /**
     * 素材标题在同一素材类型下必须唯一，避免运营位或分享链路出现同名混淆。
     */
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

    /**
     * 管理端传入的尺寸、时长和文件大小不可信，统一以对象存储中实际媒体文件的解析结果覆盖。
     * 素材只能引用本系统公开桶的稳定 URL；临时下载文件会在当前保存流程结束前删除。
     */
    private void populateMediaMetadata(DistMaterial material) {
        switch (material.getMaterialType()) {
            case POSTER -> populatePosterMetadata(material);
            case VIDEO -> populateVideoMetadata(material);
            case ARTICLE -> {
                // 文章不对应独立媒体文件，切换类型时也不能保留上一次海报或视频的元数据。
                material.setPosterWidth(null);
                material.setPosterHeight(null);
                material.setVideoDuration(null);
                material.setFileSize(null);
            }
            default -> throw new ServiceException("素材类型不支持");
        }
    }

    /** 前端字段仅为页面回显，保存时必须清空后再从实际文件重新生成。 */
    private void clearSubmittedMediaMetadata(DistMaterial material) {
        material.setPosterWidth(null);
        material.setPosterHeight(null);
        material.setVideoDuration(null);
        material.setFileSize(null);
    }

    private void populatePosterMetadata(DistMaterial material) {
        Path localFile = objectStorageService.downloadPublicObjectToTemporaryFile(material.getContentUrl());
        try {
            JavaCvMediaUtil.ImageSize imageSize = JavaCvMediaUtil.getImageSize(localFile.toString());
            material.setPosterWidth(imageSize.width());
            material.setPosterHeight(imageSize.height());
            material.setVideoDuration(null);
            material.setFileSize(Files.size(localFile));
        } catch (IOException exception) {
            throw new ServiceException("读取海报文件大小失败").setDetailMessage(exception.getMessage());
        } finally {
            deleteTemporaryMediaFile(localFile);
        }
    }

    private void populateVideoMetadata(DistMaterial material) {
        Path localFile = objectStorageService.downloadPublicObjectToTemporaryFile(material.getContentUrl());
        try {
            long durationMillis = JavaCvMediaUtil.getVideoDurationMillis(localFile.toString());
            long durationSeconds = Math.max(1L, (durationMillis + 999L) / 1000L);
            if (durationSeconds > Integer.MAX_VALUE) {
                throw new ServiceException("视频时长超出可保存范围");
            }
            material.setPosterWidth(null);
            material.setPosterHeight(null);
            material.setVideoDuration((int) durationSeconds);
            material.setFileSize(Files.size(localFile));
        } catch (IOException exception) {
            throw new ServiceException("读取视频文件大小失败").setDetailMessage(exception.getMessage());
        } finally {
            deleteTemporaryMediaFile(localFile);
        }
    }

    private void deleteTemporaryMediaFile(Path localFile) {
        if (localFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(localFile);
        } catch (IOException exception) {
            throw new ServiceException("清理媒体临时文件失败").setDetailMessage(exception.getMessage());
        }
    }

    /**
     * 素材校验会同时覆盖基础字段、类型特定要求、分享要求和合规要求。
     */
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
        // 不同素材类型关注的核心内容不同，这里按类型拆分校验，避免一个巨型 if 块难以维护。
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
        // 一旦文案里出现价格敏感词或金额表达，就必须强制补价格口径，防止外发素材口径失控。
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

    /**
     * 价格风险识别既看关键词，也看显式金额，尽量把运营文案中的价格表达提前拦住。
     */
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
        // App 与后台列表都不允许客户端一次请求无界记录数，避免大页查询挤占数据库和应用内存。
        final int maxPageSize = 100;
        if (pageSize == null || pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, maxPageSize);
    }

    private String safeTrim(String value) {
        return value == null ? null : value.trim();
    }

    private String safeValue(String value) {
        return value == null ? "" : value;
    }
}
