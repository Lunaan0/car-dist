package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistHomeContent;
import com.ruoyi.server.entity.dto.DistHomeContentSaveDTO;
import com.ruoyi.server.entity.vo.DistHomeContentVO;
import com.ruoyi.server.enums.HomeContentType;
import com.ruoyi.server.mapper.DistHomeContentMapper;
import com.ruoyi.server.service.IDistHomeContentService;
import com.ruoyi.server.service.HomeFixedImageService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

/** 车主首页内容服务实现。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DistHomeContentServiceImpl extends ServiceImpl<DistHomeContentMapper, DistHomeContent> implements IDistHomeContentService {

    private static final String HOME_CONTENT_MEDIA_FOLDER = "home-content/media/";

    private final ObjectStorageService objectStorageService;
    private final HomeFixedImageService fixedImageService;

    @Override
    public IPage<DistHomeContentVO> listPage(Integer pageNum, Integer pageSize, String title, String contentType, String status) {
        HomeContentType type = resolveOptionalType(contentType);
        validateOptionalStatus(status);
        int normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        // 管理列表没有必要一次读取大量记录，限制页大小可避免异常参数拖慢后台接口。
        int normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 100);
        IPage<DistHomeContent> page = page(new Page<>(normalizedPageNum, normalizedPageSize), new LambdaQueryWrapper<DistHomeContent>()
            .like(StringUtils.isNotEmpty(title), DistHomeContent::getTitle, title)
            .eq(type != null, DistHomeContent::getContentType, type)
            .eq(StringUtils.isNotEmpty(status), DistHomeContent::getStatus, status)
            .orderByAsc(DistHomeContent::getSortOrder)
            .orderByDesc(DistHomeContent::getId));
        return page.convert(this::toView);
    }

    @Override
    public DistHomeContentVO getContentDetail(Long id) {
        return toView(requireContent(id));
    }

    @Override
    public void addContent(DistHomeContentSaveDTO saveDTO) {
        save(newContent(saveDTO));
    }

    @Override
    public void updateContent(DistHomeContentSaveDTO saveDTO) {
        if (saveDTO.getId() == null) {
            throw new ServiceException("编辑首页内容时内容ID不能为空");
        }
        DistHomeContent content = requireContent(saveDTO.getId());
        fillContent(content, saveDTO);
        updateById(content);
    }

    @Override
    public ObjectStorageUploadVo uploadContentMedia(MultipartFile file, String fileType) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        if (!isAllowedUpload(fileType, file.getContentType())) {
            throw new ServiceException("封面仅支持图片，视频仅支持MP4，手册仅支持PDF");
        }
        // 所有首页内容附件进入同一受控 OSS 目录，后续保存时可根据对象键校验资源归属。
        return objectStorageService.upload(file, HOME_CONTENT_MEDIA_FOLDER, ObjectStorageAccessPolicy.PUBLIC);
    }

    @Override
    public void removeContents(Long[] ids) {
        if (ids == null || ids.length == 0) {
            throw new ServiceException("请选择需要删除的内容");
        }
        List<DistHomeContent> contents = listByIds(List.of(ids));
        removeByIds(List.of(ids));
        // 数据库删除成功后才回收无引用的本模块 OSS 文件；外链与仍被其他内容引用的文件会被保留。
        contents.forEach(content -> {
            deleteUnusedOwnedObject(content.getCoverObjectKey());
            deleteUnusedOwnedObject(content.getContentObjectKey());
        });
    }

    @Override
    public List<DistHomeContentVO> listEnabledForApp() {
        // App 仅取得已启用记录；排序优先级由运营配置控制，类型和主键只作为稳定的并列规则。
        return list(new LambdaQueryWrapper<DistHomeContent>()
            .eq(DistHomeContent::getStatus, "0")
            .orderByAsc(DistHomeContent::getSortOrder)
            .orderByAsc(DistHomeContent::getContentType)
            .orderByDesc(DistHomeContent::getId)).stream().map(this::toView).collect(Collectors.toList());
    }

    private DistHomeContent requireContent(Long id) {
        DistHomeContent content = getById(id);
        if (content == null) {
            throw new ServiceException("首页内容不存在");
        }
        return content;
    }

    private DistHomeContent newContent(DistHomeContentSaveDTO saveDTO) {
        DistHomeContent content = new DistHomeContent();
        fillContent(content, saveDTO);
        return content;
    }

    private void fillContent(DistHomeContent content, DistHomeContentSaveDTO saveDTO) {
        HomeContentType contentType = resolveRequiredType(saveDTO.getContentType());
        String status = StringUtils.trim(saveDTO.getStatus());
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态仅支持0启用或1停用");
        }
        String coverObjectKey = StringUtils.trim(saveDTO.getCoverObjectKey());
        validateObjectKey(coverObjectKey, "cover");
        String targetUrl = StringUtils.trim(saveDTO.getTargetUrl());
        String contentObjectKey = StringUtils.trim(saveDTO.getContentObjectKey());
        String mediaType = resolveMediaType(contentType, saveDTO.getMediaType(), targetUrl);
        validateContentFields(contentType, mediaType, targetUrl, contentObjectKey);
        content.setTitle(StringUtils.trim(saveDTO.getTitle()));
        content.setContentType(contentType);
        content.setMediaType(mediaType);
        content.setCoverObjectKey(coverObjectKey);
        content.setTargetUrl(contentType == HomeContentType.AD && "link".equals(mediaType) ? targetUrl : null);
        content.setContentObjectKey((contentType == HomeContentType.VIDEO || contentType == HomeContentType.MANUAL
                || (contentType == HomeContentType.AD && "video".equals(mediaType))) ? contentObjectKey : null);
        content.setSortOrder(saveDTO.getSortOrder());
        content.setStatus(status);
    }

    private void validateContentFields(HomeContentType contentType, String mediaType, String targetUrl, String contentObjectKey) {
        if (contentType == HomeContentType.AD) {
            if ("link".equals(mediaType)) {
                if (StringUtils.isEmpty(targetUrl)) throw new ServiceException("外部广告跳转地址不能为空");
                if (!targetUrl.startsWith("/pages/") && !targetUrl.startsWith("https://")) {
                    throw new ServiceException("外部广告跳转地址仅支持HTTPS外链或/pages/开头的小程序页面");
                }
                if (StringUtils.isNotEmpty(contentObjectKey)) throw new ServiceException("外部广告不允许上传内容文件");
            } else if ("image".equals(mediaType)) {
                if (StringUtils.isNotEmpty(targetUrl) || StringUtils.isNotEmpty(contentObjectKey)) {
                    throw new ServiceException("图片广告不允许填写跳转地址或上传内容文件");
                }
            } else if ("video".equals(mediaType)) {
                if (StringUtils.isNotEmpty(targetUrl)) throw new ServiceException("视频广告不允许填写跳转地址");
                validateObjectKey(contentObjectKey, "video");
            } else {
                throw new ServiceException("广告媒体类型不合法");
            }
            return;
        }
        if (StringUtils.isNotEmpty(targetUrl)) throw new ServiceException("学习视频和手册不允许填写跳转地址");
        validateObjectKey(contentObjectKey, contentType == HomeContentType.VIDEO ? "video" : "manual");
    }

    private boolean isAllowedUpload(String fileType, String contentType) {
        if ("cover".equals(fileType)) {
            return contentType != null && contentType.startsWith("image/");
        }
        if ("video".equals(fileType) || "ad-video".equals(fileType)) {
            return "video/mp4".equals(contentType);
        }
        return "manual".equals(fileType) && "application/pdf".equals(contentType);
    }

    private void deleteUnusedOwnedObject(String objectKey) {
        if (StringUtils.isEmpty(objectKey)) {
            return;
        }
        try {
            if (!objectKey.startsWith(HOME_CONTENT_MEDIA_FOLDER) || isObjectKeyInUse(objectKey)) {
                return;
            }
            objectStorageService.delete(null, objectKey);
        } catch (ServiceException exception) {
            // 文件回收失败不影响已完成的业务删除；错误日志用于后续排查或由 OSS 生命周期规则兜底清理。
            log.warn("首页内容OSS文件回收失败，对象键：{}", objectKey, exception);
        }
    }

    private boolean isObjectKeyInUse(String objectKey) {
        return fixedImageService.listKeys().containsValue(objectKey) || exists(new LambdaQueryWrapper<DistHomeContent>()
            .eq(DistHomeContent::getCoverObjectKey, objectKey)
            .or()
            .eq(DistHomeContent::getContentObjectKey, objectKey));
    }

    /** 校验对象键而不是 URL，避免客户端借由 URL 注入访问其他 OSS 文件。 */
    private void validateObjectKey(String objectKey, String fileType) {
        if (StringUtils.isEmpty(objectKey) || !objectKey.startsWith(HOME_CONTENT_MEDIA_FOLDER)
                || objectKey.contains("..") || objectKey.contains("\\")) {
            throw new ServiceException("请使用首页内容模块上传到 OSS 的文件");
        }
        String lowerKey = objectKey.toLowerCase();
        if ("cover".equals(fileType) && !(lowerKey.endsWith(".png") || lowerKey.endsWith(".jpg")
                || lowerKey.endsWith(".jpeg") || lowerKey.endsWith(".webp") || lowerKey.endsWith(".gif"))) {
            throw new ServiceException("封面必须使用图片文件");
        }
        if (("video".equals(fileType) || "ad-video".equals(fileType)) && !lowerKey.endsWith(".mp4")) {
            throw new ServiceException("视频必须使用 MP4 文件");
        }
        if ("manual".equals(fileType) && !lowerKey.endsWith(".pdf")) {
            throw new ServiceException("使用手册必须使用 PDF 文件");
        }
    }

    /** URL 仅在读取时生成，生成失败不影响管理列表中的对象键和其他记录。 */
    private DistHomeContentVO toView(DistHomeContent content) {
        DistHomeContentVO view = new DistHomeContentVO();
        org.springframework.beans.BeanUtils.copyProperties(content, view);
        view.setCoverUrl(resolvePreviewUrl(content.getCoverObjectKey()));
        view.setContentUrl(resolvePreviewUrl(content.getContentObjectKey()));
        return view;
    }

    private String resolvePreviewUrl(String objectKey) {
        if (StringUtils.isEmpty(objectKey)) {
            return null;
        }
        try {
            return objectStorageService.getPublicObjectUrl(objectKey);
        } catch (ServiceException exception) {
            log.warn("首页内容预览地址生成失败，对象键：{}", objectKey, exception);
            return null;
        }
    }

    private void validateOptionalStatus(String status) {
        if (StringUtils.isNotEmpty(status) && !"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态筛选仅支持0启用或1停用");
        }
    }

    /** 广告媒体单独建模；旧请求未带媒体类型时，有链接则兼容推导为外部广告，否则默认为图片广告。 */
    private String resolveMediaType(HomeContentType contentType, String requestedMediaType, String targetUrl) {
        if (contentType == HomeContentType.AD) {
            if (StringUtils.isEmpty(requestedMediaType)) return StringUtils.isNotEmpty(targetUrl) ? "link" : "image";
            if ("external_ad".equalsIgnoreCase(requestedMediaType)) return "link";
            if ("link".equalsIgnoreCase(requestedMediaType)) return "link";
            if ("image".equalsIgnoreCase(requestedMediaType)) return "image";
            if ("video".equalsIgnoreCase(requestedMediaType)) return "video";
            throw new ServiceException("广告媒体类型不合法");
        }
        if (contentType == HomeContentType.VIDEO) return "video";
        if (contentType == HomeContentType.MANUAL) return "pdf";
        throw new ServiceException("首页内容类型不合法");
    }

    private HomeContentType resolveRequiredType(String code) {
        HomeContentType type = resolveType(code);
        if (type == null) {
            throw new ServiceException("首页内容类型不合法");
        }
        return type;
    }

    private HomeContentType resolveOptionalType(String code) {
        if (StringUtils.isEmpty(code)) {
            return null;
        }
        HomeContentType type = HomeContentType.getByCode(code);
        if (type == null) {
            throw new ServiceException("首页内容类型不合法");
        }
        return type;
    }

    private HomeContentType resolveType(String code) {
        return StringUtils.isEmpty(code) ? null : HomeContentType.getByCode(code);
    }
}
