package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistAppConfig;
import com.ruoyi.server.entity.domain.DistAppFeedback;
import com.ruoyi.server.entity.domain.DistAppVersion;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AppConfigSaveDTO;
import com.ruoyi.server.entity.dto.AppFeedbackCreateDTO;
import com.ruoyi.server.entity.dto.AppFeedbackHandleDTO;
import com.ruoyi.server.entity.dto.AppVersionSaveDTO;
import com.ruoyi.server.entity.vo.AppFeedbackVO;
import com.ruoyi.server.entity.vo.AppPackageUploadVO;
import com.ruoyi.server.entity.vo.AppConfigVO;
import com.ruoyi.server.entity.vo.AppVersionCheckVO;
import com.ruoyi.server.mapper.DistAppConfigMapper;
import com.ruoyi.server.mapper.DistAppFeedbackMapper;
import com.ruoyi.server.mapper.DistAppVersionMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** App 关于信息、版本发布和意见反馈的统一运营服务。 */
@Service
@RequiredArgsConstructor
public class AppOperationsService {
    private static final Set<String> PLATFORMS = Set.of("android", "ios");
    private static final Set<String> VERSION_STATUSES = Set.of("draft", "published", "offline");
    private static final Set<String> FEEDBACK_STATUSES = Set.of("pending", "processing", "resolved", "closed");
    private static final Set<String> FEEDBACK_CATEGORIES = Set.of("功能异常", "使用建议", "账号问题", "数据问题", "其他");
    private static final Set<String> LEGAL_CONTENT_TYPES = Set.of("url", "text");
    private static final Pattern LEGAL_DANGEROUS_TAGS = Pattern.compile(
        "(?is)<(script|style|iframe|object|embed|form|input|button|meta|link)[^>]*>.*?</\\1\\s*>"
            + "|<(script|style|iframe|object|embed|form|input|button|meta|link)[^>]*/?>");
    private static final Pattern LEGAL_EVENT_ATTRIBUTES = Pattern.compile(
        "(?is)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)");
    private static final Pattern LEGAL_UNSAFE_URL_ATTRIBUTES = Pattern.compile(
        "(?is)\\s+(?:href|src|xlink:href)\\s*=\\s*(?:\"\\s*(?:javascript|data|vbscript|file)\\s*:[^\"]*\"|'\\s*(?:javascript|data|vbscript|file)\\s*:[^']*'|(?:javascript|data|vbscript|file)\\s*:[^\\s>]+)");
    private static final String RELEASE_FOLDER = "app-release/";

    private final DistAppConfigMapper configMapper;
    private final DistAppVersionMapper versionMapper;
    private final DistAppFeedbackMapper feedbackMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ObjectStorageService objectStorageService;
    private final ObjectMapper objectMapper;

    public DistAppConfig getConfig() {
        DistAppConfig config = configMapper.selectOne(new LambdaQueryWrapper<DistAppConfig>().orderByAsc(DistAppConfig::getId).last("LIMIT 1"));
        if (config != null) return config;
        DistAppConfig empty = new DistAppConfig();
        empty.setAppName("新车零售代理分销");
        empty.setAppDescription("新车零售代理分销 · 全链路服务");
        return empty;
    }

    public AppConfigVO getPublicConfig() {
        DistAppConfig config = getConfig();
        return AppConfigVO.builder().appName(config.getAppName()).appDescription(config.getAppDescription())
            .customerServicePhone(config.getCustomerServicePhone())
            .userAgreementType(defaultLegalType(config.getUserAgreementType()))
            .userAgreementUrl(config.getUserAgreementUrl()).userAgreementContent(sanitizeLegalHtml(config.getUserAgreementContent()))
            .privacyPolicyType(defaultLegalType(config.getPrivacyPolicyType()))
            .privacyPolicyUrl(config.getPrivacyPolicyUrl()).privacyPolicyContent(sanitizeLegalHtml(config.getPrivacyPolicyContent())).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAppConfig saveConfig(AppConfigSaveDTO dto) {
        DistAppConfig config = configMapper.selectOne(new LambdaQueryWrapper<DistAppConfig>().orderByAsc(DistAppConfig::getId).last("LIMIT 1"));
        if (config == null) config = new DistAppConfig();
        config.setAppName(dto.getAppName().trim());
        config.setAppDescription(trim(dto.getAppDescription()));
        config.setCustomerServicePhone(trim(dto.getCustomerServicePhone()));
        String agreementType = requireLegalType(dto.getUserAgreementType(), "用户协议");
        String privacyType = requireLegalType(dto.getPrivacyPolicyType(), "隐私政策");
        // 每类文档只保留当前选中的值，防止切换展示方式后旧链接或旧正文被误当成生效配置。
        config.setUserAgreementType(agreementType);
        config.setUserAgreementUrl("url".equals(agreementType) ? validateHttpsUrl(dto.getUserAgreementUrl(), "用户协议") : null);
        config.setUserAgreementContent("text".equals(agreementType) ? sanitizeLegalHtml(dto.getUserAgreementContent()) : null);
        config.setPrivacyPolicyType(privacyType);
        config.setPrivacyPolicyUrl("url".equals(privacyType) ? validateHttpsUrl(dto.getPrivacyPolicyUrl(), "隐私政策") : null);
        config.setPrivacyPolicyContent("text".equals(privacyType) ? sanitizeLegalHtml(dto.getPrivacyPolicyContent()) : null);
        if (config.getId() == null) configMapper.insert(config); else configMapper.updateById(config);
        return config;
    }

    public AppVersionCheckVO checkVersion(String platform, Long currentVersionCode) {
        String normalizedPlatform = requirePlatform(platform);
        long normalizedCode = currentVersionCode == null ? 0L : Math.max(currentVersionCode, 0L);
        DistAppVersion version = versionMapper.selectOne(new LambdaQueryWrapper<DistAppVersion>()
            .eq(DistAppVersion::getPlatform, normalizedPlatform)
            .eq(DistAppVersion::getStatus, "published")
            .gt(DistAppVersion::getVersionCode, normalizedCode)
            .orderByDesc(DistAppVersion::getVersionCode).last("LIMIT 1"));
        if (version == null) return AppVersionCheckVO.builder().updateAvailable(false).platform(normalizedPlatform).build();
        String downloadUrl = "android".equals(normalizedPlatform)
            ? resolvePublicUrl(version.getPackageObjectKey()) : version.getStoreUrl();
        // 原生端会直接下载并安装该地址；即使对象桶被误配为 HTTP，也不能把不安全地址下发到客户端。
        requireHttpsDownloadUrl(downloadUrl, normalizedPlatform);
        return AppVersionCheckVO.builder().updateAvailable(true).platform(normalizedPlatform)
            .versionName(version.getVersionName()).versionCode(version.getVersionCode())
            .releaseNotes(version.getReleaseNotes()).downloadUrl(downloadUrl)
            .packageSize(version.getPackageSize()).sha256(version.getSha256())
            .forceUpdate(Boolean.TRUE.equals(version.getForceUpdate())).build();
    }

    public IPage<DistAppVersion> listVersions(Integer pageNum, Integer pageSize, String platform, String status) {
        String normalizedPlatform = StringUtils.isEmpty(platform) ? null : requirePlatform(platform);
        if (StringUtils.isNotEmpty(status) && !VERSION_STATUSES.contains(status)) throw new ServiceException("版本状态不正确");
        return versionMapper.selectPage(new Page<>(safePage(pageNum), safeSize(pageSize)), new LambdaQueryWrapper<DistAppVersion>()
            .eq(normalizedPlatform != null, DistAppVersion::getPlatform, normalizedPlatform)
            .eq(StringUtils.isNotEmpty(status), DistAppVersion::getStatus, status)
            .orderByDesc(DistAppVersion::getVersionCode));
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveVersion(AppVersionSaveDTO dto) {
        String platform = requirePlatform(dto.getPlatform());
        String status = StringUtils.defaultIfEmpty(trim(dto.getStatus()), "draft");
        if (!VERSION_STATUSES.contains(status)) throw new ServiceException("版本状态不正确");
        String packageKey = trim(dto.getPackageObjectKey());
        String storeUrl = validateHttpsUrl(dto.getStoreUrl(), "App Store");
        if ("android".equals(platform) && (StringUtils.isEmpty(packageKey) || !packageKey.startsWith(RELEASE_FOLDER) || !packageKey.toLowerCase().endsWith(".apk"))) {
            throw new ServiceException("Android 版本必须上传本模块 APK 安装包");
        }
        if ("ios".equals(platform) && StringUtils.isEmpty(storeUrl)) throw new ServiceException("iOS 版本必须配置 App Store 地址");
        PackageFingerprint packageFingerprint = "android".equals(platform) ? readAndroidPackageFingerprint(packageKey) : null;
        if ("published".equals(status) && "android".equals(platform)) {
            // 发布前验证最终公开地址，避免 App 检查更新时才发现只能生成 HTTP 链接。
            requireHttpsDownloadUrl(objectStorageService.getPublicObjectUrl(packageKey), platform);
        }
        DistAppVersion entity = dto.getId() == null ? new DistAppVersion() : requireVersion(dto.getId());
        BeanUtils.copyProperties(dto, entity);
        entity.setPlatform(platform); entity.setStatus(status); entity.setVersionName(dto.getVersionName().trim());
        entity.setReleaseNotes(trim(dto.getReleaseNotes())); entity.setPackageObjectKey("android".equals(platform) ? packageKey : null);
        entity.setStoreUrl("ios".equals(platform) ? storeUrl : null); entity.setForceUpdate(Boolean.TRUE.equals(dto.getForceUpdate()));
        // 不信任管理端提交的包大小和摘要。发布时重新从对象存储读取 APK，确保下发给客户端的
        // SHA-256 始终对应实际安装包，便于审计并阻止伪造元数据掩盖错误包。
        entity.setPackageSize(packageFingerprint == null ? null : packageFingerprint.size());
        entity.setSha256(packageFingerprint == null ? null : packageFingerprint.sha256());
        try {
            if (entity.getId() == null) versionMapper.insert(entity); else versionMapper.updateById(entity);
        } catch (DuplicateKeyException e) { throw new ServiceException("同一平台的版本号不能重复"); }
    }

    public AppPackageUploadVO uploadAndroidPackage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getOriginalFilename() == null || !file.getOriginalFilename().toLowerCase().endsWith(".apk")) {
            throw new ServiceException("请选择 APK 安装包");
        }
        String packageSha256 = sha256(file);
        ObjectStorageUploadVo upload = objectStorageService.upload(file, RELEASE_FOLDER, ObjectStorageAccessPolicy.PUBLIC);
        return AppPackageUploadVO.builder().objectKey(upload.getObjectKey()).accessUrl(upload.getAccessUrl())
            .size(upload.getSize()).sha256(packageSha256).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createFeedback(Long userId, AppFeedbackCreateDTO dto) {
        DistUser user = distUserService.getById(userId);
        if (user == null) throw new ServiceException("用户不存在");
        String category = dto.getCategory().trim();
        if (!FEEDBACK_CATEGORIES.contains(category)) throw new ServiceException("反馈分类不正确");
        List<String> keys = dto.getAttachmentObjectKeys() == null ? Collections.emptyList() : dto.getAttachmentObjectKeys();
        String requiredPrefix = "feedback/" + userId + "/";
        for (String key : keys) {
            if (StringUtils.isEmpty(key) || !key.startsWith(requiredPrefix) || key.contains("..") || key.contains("\\")) {
                throw new ServiceException("反馈截图必须由当前账号的反馈页面上传");
            }
            String lowerKey = key.toLowerCase();
            if (!(lowerKey.endsWith(".png") || lowerKey.endsWith(".jpg") || lowerKey.endsWith(".jpeg") || lowerKey.endsWith(".webp"))) {
                throw new ServiceException("反馈附件仅支持图片");
            }
        }
        DistAppFeedback feedback = new DistAppFeedback();
        feedback.setUserId(userId); feedback.setUsername(user.getUsername());
        feedback.setRoleType(user.getRoleType() == null ? null : user.getRoleType().getCode());
        feedback.setStoreId(user.getStoreId()); feedback.setStoreName(resolveStoreName(user.getStoreId()));
        feedback.setCategory(category); feedback.setContent(dto.getContent().trim());
        feedback.setContact(trim(dto.getContact())); feedback.setAttachmentObjectKeys(writeJson(keys)); feedback.setStatus("pending");
        feedbackMapper.insert(feedback);
        return feedback.getId();
    }

    public IPage<AppFeedbackVO> listFeedback(Integer pageNum, Integer pageSize, String status, String category, String keyword) {
        if (StringUtils.isNotEmpty(status) && !FEEDBACK_STATUSES.contains(status)) throw new ServiceException("反馈状态不正确");
        IPage<DistAppFeedback> page = feedbackMapper.selectPage(new Page<>(safePage(pageNum), safeSize(pageSize)), new LambdaQueryWrapper<DistAppFeedback>()
            .eq(StringUtils.isNotEmpty(status), DistAppFeedback::getStatus, status)
            .eq(StringUtils.isNotEmpty(category), DistAppFeedback::getCategory, category)
            .and(StringUtils.isNotEmpty(keyword), wrapper -> wrapper.like(DistAppFeedback::getUsername, keyword).or().like(DistAppFeedback::getContent, keyword).or().like(DistAppFeedback::getContact, keyword))
            .orderByDesc(DistAppFeedback::getId));
        return page.convert(this::toFeedbackVO);
    }

    public AppFeedbackVO getFeedback(Long id) { return toFeedbackVO(requireFeedback(id)); }

    @Transactional(rollbackFor = Exception.class)
    public void handleFeedback(Long id, AppFeedbackHandleDTO dto) {
        if (!FEEDBACK_STATUSES.contains(dto.getStatus())) throw new ServiceException("反馈状态不正确");
        DistAppFeedback feedback = requireFeedback(id);
        feedback.setStatus(dto.getStatus()); feedback.setHandleReply(trim(dto.getReply()));
        feedback.setHandler(SecurityUtils.getUsername()); feedback.setHandledAt(LocalDateTime.now());
        feedbackMapper.updateById(feedback);
    }

    private AppFeedbackVO toFeedbackVO(DistAppFeedback entity) {
        AppFeedbackVO vo = new AppFeedbackVO(); BeanUtils.copyProperties(entity, vo);
        List<String> keys = readJson(entity.getAttachmentObjectKeys()); vo.setAttachmentObjectKeys(keys);
        vo.setAttachmentUrls(keys.stream().map(this::resolvePublicUrl).toList()); return vo;
    }
    private DistAppVersion requireVersion(Long id) { DistAppVersion v = versionMapper.selectById(id); if (v == null) throw new ServiceException("版本记录不存在"); return v; }
    private DistAppFeedback requireFeedback(Long id) { DistAppFeedback f = feedbackMapper.selectById(id); if (f == null) throw new ServiceException("反馈不存在"); return f; }
    private String resolveStoreName(Long id) { DistStore s = id == null ? null : distStoreService.getById(id); return s == null ? null : s.getStoreName(); }
    private String requirePlatform(String value) { String v = trim(value); if (!PLATFORMS.contains(v)) throw new ServiceException("平台仅支持 android 或 ios"); return v; }
    private void requireHttpsDownloadUrl(String downloadUrl, String platform) {
        if (StringUtils.isEmpty(downloadUrl) || !downloadUrl.regionMatches(true, 0, "https://", 0, 8)) {
            String message = "android".equals(platform)
                ? "Android 版本不能发布：对象存储公开地址不是 HTTPS。请将当前存储提供方的 *_PUBLIC_URL_PREFIX 配置为可从公网访问的 HTTPS 地址（例如 https://api.example.com/app/storage/public），重启后台后重试"
                : "iOS 版本下载地址未配置为 HTTPS，请检查 App Store 地址";
            throw new ServiceException(message);
        }
    }
    private String validateHttpsUrl(String value, String label) {
        String v = trim(value);
        if (StringUtils.isNotEmpty(v) && (!v.startsWith("https://") || v.length() == "https://".length())) {
            throw new ServiceException(label + "链接必须是有效的 HTTPS 地址");
        }
        return v;
    }
    private String requireLegalType(String value, String label) {
        String type = StringUtils.defaultIfEmpty(trim(value), "url");
        if (!LEGAL_CONTENT_TYPES.contains(type)) throw new ServiceException(label + "类型必须是网页地址或文本内容");
        return type;
    }
    private String sanitizeLegalHtml(String html) {
        if (StringUtils.isEmpty(html)) return null;
        // 富文本 HTML 会在 App 的 rich-text 中展示；移除可执行标签、事件属性和危险协议，保留常规排版标签。
        String sanitized = LEGAL_DANGEROUS_TAGS.matcher(html).replaceAll("");
        sanitized = LEGAL_EVENT_ATTRIBUTES.matcher(sanitized).replaceAll("");
        sanitized = LEGAL_UNSAFE_URL_ATTRIBUTES.matcher(sanitized).replaceAll("");
        return sanitized.trim();
    }
    // 升级前创建的配置记录没有类型列值时，继续按原有 URL 方式展示，兼容已保存的 HTTPS 链接。
    private String defaultLegalType(String value) { return StringUtils.defaultIfEmpty(value, "url"); }
    private String resolvePublicUrl(String key) { if (StringUtils.isEmpty(key)) return null; try { return objectStorageService.getPublicObjectUrl(key); } catch (Exception e) { return null; } }
    private String writeJson(List<String> value) { try { return objectMapper.writeValueAsString(value); } catch (Exception e) { throw new ServiceException("反馈附件保存失败"); } }
    private List<String> readJson(String value) { if (StringUtils.isEmpty(value)) return Collections.emptyList(); try { return objectMapper.readValue(value, new TypeReference<List<String>>() {}); } catch (Exception e) { return Collections.emptyList(); } }
    private String sha256(MultipartFile file) {
        // APK 可能较大，按流分块计算，避免一次性读入堆内存导致后台上传 OOM。
        try (java.io.InputStream input = file.getInputStream()) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192]; int length;
            while ((length = input.read(buffer)) >= 0) digest.update(buffer, 0, length);
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) { throw new ServiceException("安装包校验值计算失败"); }
    }
    private PackageFingerprint readAndroidPackageFingerprint(String packageKey) {
        Path temporaryFile = objectStorageService.downloadPublicObjectToTemporaryFileByKey(packageKey);
        try (java.io.InputStream input = Files.newInputStream(temporaryFile)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192]; int length;
            while ((length = input.read(buffer)) >= 0) digest.update(buffer, 0, length);
            return new PackageFingerprint(Files.size(temporaryFile), java.util.HexFormat.of().formatHex(digest.digest()));
        } catch (Exception e) {
            throw new ServiceException("安装包完整性校验失败");
        } finally {
            try { Files.deleteIfExists(temporaryFile); } catch (Exception ignored) { }
        }
    }
    private record PackageFingerprint(long size, String sha256) { }
    private int safePage(Integer v) { return Math.max(v == null ? 1 : v, 1); }
    private int safeSize(Integer v) { return Math.min(Math.max(v == null ? 20 : v, 1), 100); }
    private String trim(String value) { return value == null ? null : value.trim(); }
}
