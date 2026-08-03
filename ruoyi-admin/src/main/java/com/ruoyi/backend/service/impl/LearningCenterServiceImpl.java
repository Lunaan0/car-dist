package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistLearningCategory;
import com.ruoyi.backend.entity.domain.DistLearningContent;
import com.ruoyi.backend.entity.domain.DistLearningProgress;
import com.ruoyi.backend.entity.dto.LearningCategorySaveDTO;
import com.ruoyi.backend.entity.dto.LearningContentSaveDTO;
import com.ruoyi.backend.entity.dto.LearningProgressSaveDTO;
import com.ruoyi.backend.entity.vo.LearningCategoryVO;
import com.ruoyi.backend.entity.vo.LearningContentVO;
import com.ruoyi.backend.entity.vo.LearningProgressVO;
import com.ruoyi.backend.enums.LearningCenterConstants;
import com.ruoyi.backend.mapper.DistLearningCategoryMapper;
import com.ruoyi.backend.mapper.DistLearningContentMapper;
import com.ruoyi.backend.mapper.DistLearningProgressMapper;
import com.ruoyi.backend.service.ILearningCenterService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 学习中心业务实现。
 *
 * <p>该模块与首页运营内容完全隔离：分类负责页面配置，内容负责发布版本，
 * 进度只以 App token 对应的用户为归属，从而形成可运营、可续学、可统计的完整链路。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LearningCenterServiceImpl implements ILearningCenterService {

    private static final String MEDIA_FOLDER = "learning-center/media/";
    private static final Pattern DANGEROUS_TAGS = Pattern.compile(
        "(?is)<(script|style|iframe|object|embed|form|input|button|meta|link)[^>]*>.*?</\\1\\s*>"
            + "|<(script|style|iframe|object|embed|form|input|button|meta|link)[^>]*/?>");
    private static final Pattern EVENT_ATTRIBUTES = Pattern.compile(
        "(?is)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)");
    private static final Pattern JAVASCRIPT_PROTOCOL = Pattern.compile("(?i)javascript\\s*:");

    private final DistLearningCategoryMapper categoryMapper;
    private final DistLearningContentMapper contentMapper;
    private final DistLearningProgressMapper progressMapper;
    private final ObjectStorageService objectStorageService;

    @Override
    public List<LearningCategoryVO> listCategoriesForAdmin() {
        return categoryMapper.selectList(new LambdaQueryWrapper<DistLearningCategory>()
                .orderByAsc(DistLearningCategory::getSortOrder)
                .orderByAsc(DistLearningCategory::getId))
            .stream().map(category -> toCategoryView(category, null)).collect(Collectors.toList());
    }

    @Override
    public void updateCategory(LearningCategorySaveDTO saveDTO) {
        DistLearningCategory category = requireCategory(saveDTO.getId());
        String status = trim(saveDTO.getStatus()).toLowerCase(Locale.ROOT);
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("分类状态仅支持0启用或1停用");
        }
        validateOwnedObjectKey(saveDTO.getCoverObjectKey(), "cover", false);
        category.setCategoryName(trim(saveDTO.getCategoryName()));
        category.setSummary(trim(saveDTO.getSummary()));
        category.setFooterTip(trimToNull(saveDTO.getFooterTip()));
        category.setCoverObjectKey(trimToNull(saveDTO.getCoverObjectKey()));
        category.setSortOrder(saveDTO.getSortOrder());
        category.setStatus(status);
        categoryMapper.updateById(category);
    }

    @Override
    public IPage<LearningContentVO> listContentsForAdmin(Integer pageNum, Integer pageSize, String categoryCode,
                                                         String title, String contentType, String publishStatus) {
        validateOptionalCategoryCode(categoryCode);
        validateOptionalContentType(contentType);
        validateOptionalPublishStatus(publishStatus);
        int normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 100);
        Long categoryId = StringUtils.isEmpty(categoryCode) ? null : requireCategoryByCode(categoryCode, false).getId();
        IPage<DistLearningContent> page = contentMapper.selectPage(
            new Page<>(normalizedPageNum, normalizedPageSize),
            new LambdaQueryWrapper<DistLearningContent>()
                .eq(categoryId != null, DistLearningContent::getCategoryId, categoryId)
                .like(StringUtils.isNotEmpty(title), DistLearningContent::getTitle, trim(title))
                .eq(StringUtils.isNotEmpty(contentType), DistLearningContent::getContentType, normalize(contentType))
                .eq(StringUtils.isNotEmpty(publishStatus), DistLearningContent::getPublishStatus, normalize(publishStatus))
                .orderByAsc(DistLearningContent::getSortOrder)
                .orderByDesc(DistLearningContent::getId));
        return page.convert(content -> toContentListView(content, null, true));
    }

    @Override
    public LearningContentVO getContentForAdmin(Long id) {
        return toContentView(requireContent(id), null, true);
    }

    @Override
    @Transactional
    public Long addContent(LearningContentSaveDTO saveDTO) {
        DistLearningContent content = new DistLearningContent();
        fillEditableContent(content, saveDTO);
        content.setPublishStatus(LearningCenterConstants.STATUS_DRAFT);
        content.setDelFlag("0");
        contentMapper.insert(content);
        return content.getId();
    }

    @Override
    @Transactional
    public void updateContent(LearningContentSaveDTO saveDTO) {
        if (saveDTO.getId() == null) {
            throw new ServiceException("编辑学习内容时内容ID不能为空");
        }
        DistLearningContent content = requireContent(saveDTO.getId());
        if (LearningCenterConstants.STATUS_PUBLISHED.equals(content.getPublishStatus())) {
            throw new ServiceException("已发布内容不可直接修改，请先下架；政策更新请复制新版本");
        }
        fillEditableContent(content, saveDTO);
        contentMapper.updateById(content);
    }

    @Override
    @Transactional
    public void removeContents(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择需要删除的学习内容");
        }
        List<Long> idList = List.of(ids);
        List<DistLearningContent> contents = contentMapper.selectBatchIds(idList);
        if (contents.size() != idList.size()) {
            throw new ServiceException("部分学习内容不存在或已删除");
        }
        if (contents.stream().anyMatch(item -> !LearningCenterConstants.STATUS_DRAFT.equals(item.getPublishStatus()))) {
            throw new ServiceException("仅草稿内容可以删除，已发布内容请先下架");
        }
        contentMapper.deleteBatchIds(idList);
    }

    @Override
    @Transactional
    public void publishContent(Long id) {
        DistLearningContent content = requireContent(id);
        DistLearningCategory category = requireCategory(content.getCategoryId());
        if (!"0".equals(category.getStatus())) {
            throw new ServiceException("所属学习分类已停用，无法发布");
        }
        validateCompleteContent(content, category.getCategoryCode());
        if (LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())) {
            closePreviousOpenPolicyVersion(content);
            validatePolicyTimeOverlap(content);
        }
        content.setPublishStatus(LearningCenterConstants.STATUS_PUBLISHED);
        content.setPublishTime(LocalDateTime.now());
        contentMapper.updateById(content);
    }

    @Override
    public void offlineContent(Long id) {
        DistLearningContent content = requireContent(id);
        if (!LearningCenterConstants.STATUS_PUBLISHED.equals(content.getPublishStatus())) {
            throw new ServiceException("只有已发布内容可以下架");
        }
        content.setPublishStatus(LearningCenterConstants.STATUS_OFFLINE);
        contentMapper.updateById(content);
    }

    @Override
    @Transactional
    public Long copyPolicyVersion(Long id) {
        DistLearningContent source = requireContent(id);
        DistLearningCategory category = requireCategory(source.getCategoryId());
        if (!LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())) {
            throw new ServiceException("只有政策内容支持复制新版本");
        }
        DistLearningContent target = new DistLearningContent();
        BeanUtils.copyProperties(source, target);
        target.setId(null);
        String nextTitle = source.getTitle() + "（新版本）";
        target.setTitle(nextTitle.length() > 100 ? nextTitle.substring(0, 100) : nextTitle);
        target.setVersionNo(nextVersion(source.getVersionNo()));
        target.setPreviousContentId(source.getId());
        target.setPublishStatus(LearningCenterConstants.STATUS_DRAFT);
        target.setPublishTime(null);
        target.setEffectiveStartTime(null);
        target.setEffectiveEndTime(null);
        target.setDelFlag("0");
        target.setCreateBy(null);
        target.setCreateTime(null);
        target.setUpdateBy(null);
        target.setUpdateTime(null);
        contentMapper.insert(target);
        return target.getId();
    }

    @Override
    public ObjectStorageUploadVo uploadMedia(MultipartFile file, String fileType) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        String normalizedType = normalize(fileType).toLowerCase(Locale.ROOT);
        String mimeType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        ObjectStorageAccessPolicy policy;
        if (("cover".equals(normalizedType) || "image".equals(normalizedType)) && mimeType.startsWith("image/")) {
            policy = ObjectStorageAccessPolicy.PUBLIC;
        } else if ("video".equals(normalizedType) && "video/mp4".equals(mimeType)) {
            policy = ObjectStorageAccessPolicy.PRIVATE;
        } else if ("pdf".equals(normalizedType) && "application/pdf".equals(mimeType)) {
            policy = ObjectStorageAccessPolicy.PRIVATE;
        } else {
            throw new ServiceException("封面仅支持图片，视频仅支持MP4，手册仅支持PDF");
        }
        return objectStorageService.upload(file, MEDIA_FOLDER, policy);
    }

    @Override
    public LearningCategoryVO getCategoryForApp(Long userId, String categoryCode) {
        DistLearningCategory category = requireCategoryByCode(categoryCode, true);
        return toCategoryView(category, userId);
    }

    @Override
    public IPage<LearningContentVO> listContentsForApp(Long userId, String categoryCode, boolean history,
                                                       Integer pageNum, Integer pageSize) {
        DistLearningCategory category = requireCategoryByCode(categoryCode, true);
        int normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 50);
        LambdaQueryWrapper<DistLearningContent> query = appContentQuery(category, history)
            .orderByAsc(DistLearningContent::getSortOrder)
            .orderByDesc(DistLearningContent::getPublishTime)
            .orderByDesc(DistLearningContent::getId);
        IPage<DistLearningContent> page = contentMapper.selectPage(new Page<>(normalizedPageNum, normalizedPageSize), query);
        return page.convert(content -> toContentListView(content, userId, false));
    }

    @Override
    public LearningContentVO getContentForApp(Long userId, Long id) {
        DistLearningContent content = requireContent(id);
        DistLearningCategory category = requireCategory(content.getCategoryId());
        validateAppReadable(content, category);
        LearningContentVO view = toContentView(content, userId, false);
        boolean history = isExpiredPolicy(content, category);
        List<DistLearningContent> siblings = contentMapper.selectList(appContentQuery(category, history)
            .orderByAsc(DistLearningContent::getSortOrder)
            .orderByDesc(DistLearningContent::getPublishTime)
            .orderByDesc(DistLearningContent::getId));
        for (int index = 0; index < siblings.size(); index++) {
            if (!siblings.get(index).getId().equals(id)) {
                continue;
            }
            view.setPreviousId(index > 0 ? siblings.get(index - 1).getId() : null);
            view.setNextId(index + 1 < siblings.size() ? siblings.get(index + 1).getId() : null);
            break;
        }
        return view;
    }

    @Override
    @Transactional
    public LearningProgressVO saveProgress(Long userId, Long contentId, LearningProgressSaveDTO saveDTO) {
        DistLearningContent content = requireContent(contentId);
        DistLearningCategory category = requireCategory(content.getCategoryId());
        validateAppReadable(content, category);
        DistLearningProgress existing = progressMapper.selectOne(new LambdaQueryWrapper<DistLearningProgress>()
            .eq(DistLearningProgress::getUserId, userId)
            .eq(DistLearningProgress::getContentId, contentId));
        LocalDateTime now = LocalDateTime.now();
        DistLearningProgress progress = new DistLearningProgress();
        progress.setUserId(userId);
        progress.setContentId(contentId);
        progress.setFirstLearnTime(existing == null ? now : existing.getFirstLearnTime());
        int submittedPercent = saveDTO.getProgressPercent() == null ? 0 : saveDTO.getProgressPercent();
        int currentPercent = existing == null || existing.getProgressPercent() == null ? 0 : existing.getProgressPercent();
        boolean autoCompleted = !LearningCenterConstants.CONTENT_PDF.equals(content.getContentType()) && submittedPercent >= 90;
        boolean completed = Boolean.TRUE.equals(saveDTO.getCompleted()) || autoCompleted
            || (existing != null && LearningCenterConstants.PROGRESS_COMPLETED.equals(existing.getLearningStatus()));
        progress.setProgressPercent(completed ? 100 : Math.max(currentPercent, submittedPercent));
        progress.setLastPosition(saveDTO.getLastPosition() == null
            ? (existing == null ? BigDecimal.ZERO : existing.getLastPosition()) : saveDTO.getLastPosition());
        progress.setLearningStatus(completed ? LearningCenterConstants.PROGRESS_COMPLETED : LearningCenterConstants.PROGRESS_LEARNING);
        progress.setLastLearnTime(now);
        progress.setCompletedTime(completed
            ? (existing != null && existing.getCompletedTime() != null ? existing.getCompletedTime() : now) : null);
        progressMapper.upsertMonotonic(progress);
        DistLearningProgress saved = progressMapper.selectOne(new LambdaQueryWrapper<DistLearningProgress>()
            .eq(DistLearningProgress::getUserId, userId)
            .eq(DistLearningProgress::getContentId, contentId));
        return toProgressView(saved, category);
    }

    private void fillEditableContent(DistLearningContent content, LearningContentSaveDTO saveDTO) {
        DistLearningCategory category = requireCategoryByCode(saveDTO.getCategoryCode(), false);
        String contentType = normalize(saveDTO.getContentType());
        if (!LearningCenterConstants.CONTENT_TYPES.contains(contentType)) {
            throw new ServiceException("学习内容类型不合法");
        }
        content.setCategoryId(category.getId());
        content.setTitle(trim(saveDTO.getTitle()));
        content.setSummary(trim(saveDTO.getSummary()));
        content.setTag(trimToNull(saveDTO.getTag()));
        content.setEstimatedMinutes(saveDTO.getEstimatedMinutes());
        content.setContentType(contentType);
        content.setContentHtml(LearningCenterConstants.CONTENT_RICH_TEXT.equals(contentType)
            ? sanitizeHtml(saveDTO.getContentHtml()) : null);
        validateOwnedObjectKey(saveDTO.getCoverObjectKey(), "cover", false);
        content.setCoverObjectKey(trimToNull(saveDTO.getCoverObjectKey()));
        if (LearningCenterConstants.CONTENT_RICH_TEXT.equals(contentType)) {
            content.setMediaBucket(null);
            content.setMediaObjectKey(null);
            content.setMediaAccessPolicy(null);
        } else {
            validateOwnedObjectKey(saveDTO.getMediaObjectKey(),
                LearningCenterConstants.CONTENT_VIDEO.equals(contentType) ? "video" : "pdf", true);
            String accessPolicy = normalize(saveDTO.getMediaAccessPolicy());
            if (!ObjectStorageAccessPolicy.PUBLIC.name().equals(accessPolicy)
                    && !ObjectStorageAccessPolicy.PRIVATE.name().equals(accessPolicy)) {
                throw new ServiceException("媒体访问策略不合法");
            }
            content.setMediaBucket(trim(saveDTO.getMediaBucket()));
            content.setMediaObjectKey(trim(saveDTO.getMediaObjectKey()));
            content.setMediaAccessPolicy(accessPolicy);
        }
        content.setSortOrder(saveDTO.getSortOrder());
        if (LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())) {
            content.setPolicyCode(normalize(saveDTO.getPolicyCode()));
            content.setVersionNo(trim(saveDTO.getVersionNo()));
            content.setEffectiveStartTime(saveDTO.getEffectiveStartTime());
            content.setEffectiveEndTime(saveDTO.getEffectiveEndTime());
        } else {
            content.setPolicyCode(null);
            content.setVersionNo(null);
            content.setPreviousContentId(null);
            content.setEffectiveStartTime(null);
            content.setEffectiveEndTime(null);
        }
        validateCompleteContent(content, category.getCategoryCode());
    }

    private void validateCompleteContent(DistLearningContent content, String categoryCode) {
        if (LearningCenterConstants.CONTENT_RICH_TEXT.equals(content.getContentType())) {
            if (StringUtils.isEmpty(stripTags(content.getContentHtml()))) {
                throw new ServiceException("富文本正文不能为空");
            }
        } else if (StringUtils.isEmpty(content.getMediaBucket()) || StringUtils.isEmpty(content.getMediaObjectKey())) {
            throw new ServiceException("视频或PDF内容必须先上传对应文件");
        }
        if (LearningCenterConstants.CATEGORY_POLICY.equals(categoryCode)) {
            if (StringUtils.isEmpty(content.getPolicyCode()) || StringUtils.isEmpty(content.getVersionNo())
                    || content.getEffectiveStartTime() == null) {
                throw new ServiceException("政策内容必须填写政策编码、版本号和生效时间");
            }
            if (content.getEffectiveEndTime() != null
                    && !content.getEffectiveEndTime().isAfter(content.getEffectiveStartTime())) {
                throw new ServiceException("政策失效时间必须晚于生效时间");
            }
        }
    }

    private void validatePolicyTimeOverlap(DistLearningContent current) {
        List<DistLearningContent> versions = contentMapper.selectList(new LambdaQueryWrapper<DistLearningContent>()
            .eq(DistLearningContent::getPolicyCode, current.getPolicyCode())
            .eq(DistLearningContent::getPublishStatus, LearningCenterConstants.STATUS_PUBLISHED)
            .ne(current.getId() != null, DistLearningContent::getId, current.getId()));
        for (DistLearningContent other : versions) {
            boolean currentStartsBeforeOtherEnds = other.getEffectiveEndTime() == null
                || !current.getEffectiveStartTime().isAfter(other.getEffectiveEndTime());
            boolean otherStartsBeforeCurrentEnds = current.getEffectiveEndTime() == null
                || !other.getEffectiveStartTime().isAfter(current.getEffectiveEndTime());
            if (currentStartsBeforeOtherEnds && otherStartsBeforeCurrentEnds) {
                throw new ServiceException("同一政策编码的已发布版本生效时间不能重叠");
            }
        }
    }

    /**
     * 新版本从某一时刻接替旧版本时，自动把同政策编码的开放版本截止到前一秒。
     * 已经具有明确失效时间的历史版本不会被后台静默改写，若仍重叠则由发布校验拒绝。
     */
    private void closePreviousOpenPolicyVersion(DistLearningContent current) {
        List<DistLearningContent> openVersions = contentMapper.selectList(
            new LambdaQueryWrapper<DistLearningContent>()
                .eq(DistLearningContent::getPolicyCode, current.getPolicyCode())
                .eq(DistLearningContent::getPublishStatus, LearningCenterConstants.STATUS_PUBLISHED)
                .isNull(DistLearningContent::getEffectiveEndTime)
                .ne(current.getId() != null, DistLearningContent::getId, current.getId()));
        for (DistLearningContent previous : openVersions) {
            if (previous.getEffectiveStartTime() == null
                    || !previous.getEffectiveStartTime().isBefore(current.getEffectiveStartTime())) {
                throw new ServiceException("新政策版本的生效时间必须晚于当前开放版本");
            }
            previous.setEffectiveEndTime(current.getEffectiveStartTime().minusSeconds(1));
            contentMapper.updateById(previous);
        }
    }

    private LambdaQueryWrapper<DistLearningContent> appContentQuery(DistLearningCategory category, boolean history) {
        LocalDateTime now = LocalDateTime.now();
        LambdaQueryWrapper<DistLearningContent> query = new LambdaQueryWrapper<DistLearningContent>()
            .eq(DistLearningContent::getCategoryId, category.getId())
            .eq(DistLearningContent::getPublishStatus, LearningCenterConstants.STATUS_PUBLISHED);
        if (!LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())) {
            return query;
        }
        if (history) {
            return query.isNotNull(DistLearningContent::getEffectiveEndTime)
                .lt(DistLearningContent::getEffectiveEndTime, now);
        }
        return query.le(DistLearningContent::getEffectiveStartTime, now)
            .and(wrapper -> wrapper.isNull(DistLearningContent::getEffectiveEndTime)
                .or().ge(DistLearningContent::getEffectiveEndTime, now));
    }

    private void validateAppReadable(DistLearningContent content, DistLearningCategory category) {
        if (!"0".equals(category.getStatus())
                || !LearningCenterConstants.STATUS_PUBLISHED.equals(content.getPublishStatus())) {
            throw new ServiceException("学习内容不存在或已下架");
        }
        if (LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())
                && (content.getEffectiveStartTime() == null
                || content.getEffectiveStartTime().isAfter(LocalDateTime.now()))) {
            throw new ServiceException("该政策尚未生效");
        }
    }

    private LearningCategoryVO toCategoryView(DistLearningCategory category, Long userId) {
        LearningCategoryVO view = new LearningCategoryVO();
        BeanUtils.copyProperties(category, view);
        view.setCoverUrl(resolvePublicUrl(category.getCoverObjectKey()));
        List<DistLearningContent> contents = contentMapper.selectList(appContentQuery(category, false)
            .orderByAsc(DistLearningContent::getSortOrder)
            .orderByDesc(DistLearningContent::getId));
        view.setContentCount((long) contents.size());
        if (userId == null || contents.isEmpty()) {
            view.setCompletedCount(0L);
            view.setProgressPercent(0);
            return view;
        }
        List<Long> contentIds = contents.stream().map(DistLearningContent::getId).toList();
        List<DistLearningProgress> progressList = progressMapper.selectList(new LambdaQueryWrapper<DistLearningProgress>()
            .eq(DistLearningProgress::getUserId, userId)
            .in(DistLearningProgress::getContentId, contentIds)
            .orderByDesc(DistLearningProgress::getLastLearnTime));
        Set<Long> completedIds = progressList.stream()
            .filter(item -> LearningCenterConstants.PROGRESS_COMPLETED.equals(item.getLearningStatus()))
            .map(DistLearningProgress::getContentId).collect(Collectors.toSet());
        view.setCompletedCount((long) completedIds.size());
        view.setProgressPercent(percent(completedIds.size(), contents.size()));
        DistLearningProgress continuing = progressList.stream()
            .filter(item -> LearningCenterConstants.PROGRESS_LEARNING.equals(item.getLearningStatus()))
            .findFirst().orElse(null);
        Long continueId = continuing == null
            ? contents.stream().map(DistLearningContent::getId).filter(id -> !completedIds.contains(id)).findFirst().orElse(null)
            : continuing.getContentId();
        if (continueId != null) {
            view.setContinueContentId(continueId);
            contents.stream().filter(item -> item.getId().equals(continueId)).findFirst()
                .ifPresent(item -> view.setContinueContentTitle(item.getTitle()));
        }
        return view;
    }

    private LearningContentVO toContentView(DistLearningContent content, Long userId, boolean admin) {
        LearningContentVO view = new LearningContentVO();
        BeanUtils.copyProperties(content, view);
        DistLearningCategory category = requireCategory(content.getCategoryId());
        view.setCategoryCode(category.getCategoryCode());
        view.setCategoryName(category.getCategoryName());
        view.setCoverUrl(resolvePublicUrl(content.getCoverObjectKey()));
        view.setMediaUrl(resolveMediaUrl(content));
        if (userId != null) {
            DistLearningProgress progress = progressMapper.selectOne(new LambdaQueryWrapper<DistLearningProgress>()
                .eq(DistLearningProgress::getUserId, userId)
                .eq(DistLearningProgress::getContentId, content.getId()));
            if (progress != null) {
                view.setProgressPercent(progress.getProgressPercent());
                view.setLastPosition(progress.getLastPosition());
                view.setLearningStatus(progress.getLearningStatus());
            } else {
                view.setProgressPercent(0);
            }
        }
        if (admin) {
            Long learners = progressMapper.selectCount(new LambdaQueryWrapper<DistLearningProgress>()
                .eq(DistLearningProgress::getContentId, content.getId()));
            Long completed = progressMapper.selectCount(new LambdaQueryWrapper<DistLearningProgress>()
                .eq(DistLearningProgress::getContentId, content.getId())
                .eq(DistLearningProgress::getLearningStatus, LearningCenterConstants.PROGRESS_COMPLETED));
            view.setLearningUserCount(learners);
            view.setCompletedCount(completed);
            view.setCompletionRate(percent(completed, learners));
        } else {
            // App 只取得渲染所需的临时 URL，不暴露对象存储内部定位信息。
            view.setMediaBucket(null);
            view.setMediaObjectKey(null);
            view.setMediaAccessPolicy(null);
        }
        return view;
    }

    private LearningContentVO toContentListView(DistLearningContent content, Long userId, boolean admin) {
        LearningContentVO view = toContentView(content, userId, admin);
        // 列表不携带正文，也不为每一行生成媒体签名地址；进入详情时再获取完整内容。
        view.setContentHtml(null);
        view.setMediaUrl(null);
        return view;
    }

    private LearningProgressVO toProgressView(DistLearningProgress progress, DistLearningCategory category) {
        LearningProgressVO view = new LearningProgressVO();
        view.setContentId(progress.getContentId());
        view.setProgressPercent(progress.getProgressPercent());
        view.setLastPosition(progress.getLastPosition());
        view.setLearningStatus(progress.getLearningStatus());
        view.setLastLearnTime(progress.getLastLearnTime());
        view.setCompletedTime(progress.getCompletedTime());
        List<Long> currentContentIds = contentMapper.selectList(appContentQuery(category, false)).stream()
            .map(DistLearningContent::getId).toList();
        long total = currentContentIds.size();
        long completed = currentContentIds.isEmpty() ? 0L : progressMapper.selectCount(
            new LambdaQueryWrapper<DistLearningProgress>()
                .eq(DistLearningProgress::getUserId, progress.getUserId())
                .in(DistLearningProgress::getContentId, currentContentIds)
                .eq(DistLearningProgress::getLearningStatus, LearningCenterConstants.PROGRESS_COMPLETED));
        view.setCategoryContentCount(total);
        view.setCategoryCompletedCount(completed);
        view.setCategoryProgressPercent(percent(completed, total));
        return view;
    }

    private DistLearningCategory requireCategory(Long id) {
        DistLearningCategory category = id == null ? null : categoryMapper.selectById(id);
        if (category == null) {
            throw new ServiceException("学习分类不存在");
        }
        return category;
    }

    private DistLearningCategory requireCategoryByCode(String categoryCode, boolean enabledOnly) {
        String normalized = normalize(categoryCode);
        if (!LearningCenterConstants.CATEGORY_CODES.contains(normalized)) {
            throw new ServiceException("学习分类编码不合法");
        }
        DistLearningCategory category = categoryMapper.selectOne(new LambdaQueryWrapper<DistLearningCategory>()
            .eq(DistLearningCategory::getCategoryCode, normalized));
        if (category == null || (enabledOnly && !"0".equals(category.getStatus()))) {
            throw new ServiceException("学习分类不存在或已停用");
        }
        return category;
    }

    private DistLearningContent requireContent(Long id) {
        DistLearningContent content = id == null ? null : contentMapper.selectById(id);
        if (content == null) {
            throw new ServiceException("学习内容不存在");
        }
        return content;
    }

    private void validateOptionalCategoryCode(String value) {
        if (StringUtils.isNotEmpty(value) && !LearningCenterConstants.CATEGORY_CODES.contains(normalize(value))) {
            throw new ServiceException("学习分类编码不合法");
        }
    }

    private void validateOptionalContentType(String value) {
        if (StringUtils.isNotEmpty(value) && !LearningCenterConstants.CONTENT_TYPES.contains(normalize(value))) {
            throw new ServiceException("学习内容类型不合法");
        }
    }

    private void validateOptionalPublishStatus(String value) {
        if (StringUtils.isNotEmpty(value) && !LearningCenterConstants.PUBLISH_STATUSES.contains(normalize(value))) {
            throw new ServiceException("发布状态不合法");
        }
    }

    private void validateOwnedObjectKey(String objectKey, String fileType, boolean required) {
        String key = trimToNull(objectKey);
        if (key == null) {
            if (required) {
                throw new ServiceException("请先通过学习中心上传对应文件");
            }
            return;
        }
        if (!key.startsWith(MEDIA_FOLDER) || key.contains("..") || key.contains("\\")) {
            throw new ServiceException("请使用学习中心上传的文件");
        }
        String lower = key.toLowerCase(Locale.ROOT);
        if ("cover".equals(fileType) && !(lower.endsWith(".png") || lower.endsWith(".jpg")
                || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif"))) {
            throw new ServiceException("封面必须是图片文件");
        }
        if ("video".equals(fileType) && !lower.endsWith(".mp4")) {
            throw new ServiceException("视频必须是MP4文件");
        }
        if ("pdf".equals(fileType) && !lower.endsWith(".pdf")) {
            throw new ServiceException("手册必须是PDF文件");
        }
    }

    private String sanitizeHtml(String html) {
        if (StringUtils.isEmpty(html)) {
            return null;
        }
        String sanitized = DANGEROUS_TAGS.matcher(html).replaceAll("");
        sanitized = EVENT_ATTRIBUTES.matcher(sanitized).replaceAll("");
        sanitized = JAVASCRIPT_PROTOCOL.matcher(sanitized).replaceAll("");
        return sanitized.trim();
    }

    private String stripTags(String html) {
        return html == null ? "" : html.replaceAll("(?is)<[^>]+>", "").replace("&nbsp;", " ").trim();
    }

    private String resolvePublicUrl(String objectKey) {
        if (StringUtils.isEmpty(objectKey)) {
            return null;
        }
        try {
            return objectStorageService.getPublicObjectUrl(objectKey);
        } catch (ServiceException exception) {
            log.warn("学习中心公开资源地址生成失败，对象键：{}", objectKey, exception);
            return null;
        }
    }

    private String resolveMediaUrl(DistLearningContent content) {
        if (StringUtils.isEmpty(content.getMediaObjectKey())) {
            return null;
        }
        try {
            if (ObjectStorageAccessPolicy.PRIVATE.name().equals(content.getMediaAccessPolicy())) {
                return objectStorageService.createPresignedGetUrl(content.getMediaBucket(), content.getMediaObjectKey());
            }
            return objectStorageService.getPublicObjectUrl(content.getMediaObjectKey());
        } catch (ServiceException exception) {
            log.warn("学习中心媒体地址生成失败，内容ID：{}", content.getId(), exception);
            return null;
        }
    }

    private boolean isExpiredPolicy(DistLearningContent content, DistLearningCategory category) {
        return LearningCenterConstants.CATEGORY_POLICY.equals(category.getCategoryCode())
            && content.getEffectiveEndTime() != null
            && content.getEffectiveEndTime().isBefore(LocalDateTime.now());
    }

    private int percent(long completed, long total) {
        if (total <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(completed * 100L)
            .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP).intValue();
    }

    private String nextVersion(String version) {
        String value = trimToNull(version);
        if (value == null) {
            return "2";
        }
        try {
            String prefix = value.toLowerCase(Locale.ROOT).startsWith("v") ? "v" : "";
            String digits = prefix.isEmpty() ? value : value.substring(1);
            return prefix + (Integer.parseInt(digits) + 1);
        } catch (NumberFormatException ignored) {
            return value + "-next";
        }
    }

    private String normalize(String value) {
        return trim(value).toUpperCase(Locale.ROOT);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        String trimmed = trim(value);
        return trimmed.isEmpty() ? null : trimmed;
    }
}
