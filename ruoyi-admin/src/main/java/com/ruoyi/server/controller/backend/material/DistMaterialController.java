package com.ruoyi.server.controller.backend.material;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.server.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.server.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.server.entity.dto.DistMaterialPageDTO;
import com.ruoyi.server.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.server.entity.vo.DistMaterialFormOptionsVO;
import com.ruoyi.server.entity.vo.DistMaterialManageVO;
import com.ruoyi.server.entity.vo.DistMaterialExportVO;
import com.ruoyi.server.service.IDistMaterialService;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/dist-material")
@RequiredArgsConstructor
public class DistMaterialController {

    private static final String MATERIAL_MEDIA_FOLDER = "material/media";

    private final IDistMaterialService distMaterialService;
    private final ObjectStorageService objectStorageService;

    @PreAuthorize("@ss.hasPermi('dist:material:list')")
    @GetMapping("/list")
    public Result<IPage<DistMaterialManageVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                            @RequestParam(defaultValue = "10") Integer pageSize,
                                            @RequestParam(required = false) String title,
                                            @RequestParam(required = false) String materialType,
                                            @RequestParam(required = false) String categoryName,
                                            @RequestParam(required = false) String topicName,
                                            @RequestParam(required = false) String applicableModel,
                                            @RequestParam(required = false) String auditStatus,
                                            @RequestParam(required = false) String status) {
        DistMaterialPageDTO pageDTO = new DistMaterialPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setTitle(title);
        pageDTO.setMaterialType(materialType);
        pageDTO.setCategoryName(categoryName);
        pageDTO.setTopicName(topicName);
        pageDTO.setApplicableModel(applicableModel);
        pageDTO.setAuditStatus(auditStatus);
        pageDTO.setStatus(status);
        return Result.success(distMaterialService.listPage(pageDTO));
    }

    @Log(title = "营销素材管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:material:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response,
                       @RequestParam(required = false) String title,
                       @RequestParam(required = false) String materialType,
                       @RequestParam(required = false) String categoryName,
                       @RequestParam(required = false) String topicName,
                       @RequestParam(required = false) String applicableModel,
                       @RequestParam(required = false) String auditStatus,
                       @RequestParam(required = false) String status) throws Exception {
        DistMaterialPageDTO pageDTO = new DistMaterialPageDTO();
        pageDTO.setTitle(title);
        pageDTO.setMaterialType(materialType);
        pageDTO.setCategoryName(categoryName);
        pageDTO.setTopicName(topicName);
        pageDTO.setApplicableModel(applicableModel);
        pageDTO.setAuditStatus(auditStatus);
        pageDTO.setStatus(status);
        List<DistMaterialExportVO> list = distMaterialService.listExportData(pageDTO);
        String fileName = URLEncoder.encode("营销素材数据", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName + ".xlsx");
        ExcelUtil<DistMaterialExportVO> util = new ExcelUtil<>(DistMaterialExportVO.class);
        util.exportExcel(response, list, "营销素材数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:material:query')")
    @GetMapping("/{id}")
    public Result<DistMaterialManageVO> getInfo(@PathVariable Long id) {
        return Result.success(distMaterialService.getManageInfo(id));
    }

    /**
     * 为已保存的营销素材生成稳定的业务服务代理地址。
     *
     * <p>历史表中保存的是公开桶稳定地址，管理端回显时不能直接依赖该地址可被浏览器访问。
     * 这里先从稳定地址解析对象键并限制到营销素材目录，再返回公开对象代理地址；客户端不能直接
     * 访问 RustFS 内部主机，代理地址也不会因短时签名过期而失效。</p>
     */
    @PreAuthorize("@ss.hasPermi('dist:material:query')")
    @GetMapping("/media-preview-url")
    public Result<String> getMediaPreviewUrl(@RequestParam("objectUrl") String objectUrl) {
        try {
            String objectKey = objectStorageService.resolvePublicObjectKey(objectUrl);
            if (!objectKey.startsWith(MATERIAL_MEDIA_FOLDER + "/")) {
                throw new ServiceException("不允许读取非营销素材文件");
            }
            // getPublicObjectUrl 会检查公开对象仍然存在；回显时固定返回业务服务代理路径，
            // 避免把部署配置中的 localhost 或 RustFS 内网域名传给管理端浏览器。
            objectStorageService.getPublicObjectUrl(objectKey);
            return Result.success("/app/storage/public/" + UriUtils.encodePath(objectKey, StandardCharsets.UTF_8));
        } catch (ServiceException exception) {
            if (!isObjectStorageUnavailable(exception)) {
                throw exception;
            }
            // 预览地址只服务于管理端页面回显。OSS 未配置时返回空地址，让前端展示占位图；
            // 上传、保存、下载等强依赖对象存储的业务入口仍继续抛出配置异常，避免静默丢文件。
            return Result.success("");
        }
    }

    /**
     * 返回素材录入时可选择的启用车型。分类使用管理端约定的固定选项，专题和标签仍按业务文案填写。
     */
    @PreAuthorize("@ss.hasAnyPermi('dist:material:add,dist:material:edit')")
    @GetMapping("/form-options")
    public Result<DistMaterialFormOptionsVO> formOptions() {
        return Result.success(distMaterialService.listFormOptions());
    }

    @PreAuthorize("@ss.hasPermi('dist:material:add')")
    @Log(title = "营销素材管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistMaterialAdminSaveDTO saveDTO) {
        distMaterialService.addMaterial(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:edit')")
    @Log(title = "营销素材管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistMaterialAdminSaveDTO saveDTO) {
        distMaterialService.editMaterial(saveDTO);
        return Result.success();
    }

    /**
     * 营销素材统一上传到公开对象桶。上传服务先完成文件头、扩展名、MIME 和大小校验，
     * 上传接口只负责文件校验和对象存储。JavaCV 元数据解析在素材保存后异步执行，避免长视频阻塞保存响应。
     */
    @PreAuthorize("@ss.hasAnyPermi('dist:material:add,dist:material:edit')")
    @Log(title = "营销素材管理", businessType = BusinessType.INSERT)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ObjectStorageUploadVo> upload(@RequestParam("file") MultipartFile file) {
        ObjectStorageUploadVo uploaded = objectStorageService.upload(
            file, MATERIAL_MEDIA_FOLDER, ObjectStorageAccessPolicy.PUBLIC);
        if (!uploaded.getContentType().startsWith("image/") && !"video/mp4".equals(uploaded.getContentType())) {
            objectStorageService.deletePublicObjectByUrl(uploaded.getAccessUrl());
            throw new ServiceException("营销素材仅支持图片和 MP4 视频");
        }
        return Result.success(uploaded);
    }

    @PreAuthorize("@ss.hasPermi('dist:material:remove')")
    @Log(title = "营销素材管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distMaterialService.removeMaterial(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:audit')")
    @Log(title = "营销素材审核", businessType = BusinessType.UPDATE)
    @PostMapping("/audit")
    public Result<Void> audit(@Valid @RequestBody DistMaterialAuditDTO auditDTO) {
        distMaterialService.auditMaterial(auditDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:publish')")
    @Log(title = "营销素材上架", businessType = BusinessType.UPDATE)
    @PostMapping("/publish")
    public Result<Void> publish(@Valid @RequestBody DistMaterialPublishDTO publishDTO) {
        distMaterialService.publishMaterial(publishDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:offline')")
    @Log(title = "营销素材下架", businessType = BusinessType.UPDATE)
    @PostMapping("/offline")
    public Result<Void> offline(@Valid @RequestBody DistMaterialOfflineDTO offlineDTO) {
        distMaterialService.offlineMaterial(offlineDTO);
        return Result.success();
    }

    private boolean isObjectStorageUnavailable(ServiceException exception) {
        String message = exception.getMessage();
        return "对象存储服务未启用".equals(message) || "对象存储 S3 配置不完整".equals(message);
    }

}
