package com.ruoyi.backend.controller.dist.material;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.backend.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.backend.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.backend.entity.vo.DistMaterialFormOptionsVO;
import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.service.IDistMaterialService;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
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

import static com.ruoyi.backend.utils.EnumUtils.resolveEnum;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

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
    public Result<IPage<DistMaterial>> list(@RequestParam(defaultValue = "1") Integer pageNum,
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
    @GetMapping("/export")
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
        List<DistMaterial> list = distMaterialService.listByQuery(pageDTO);
        String fileName = URLEncoder.encode("营销素材数据", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName + ".xlsx");
        ExcelUtil<DistMaterial> util = new ExcelUtil<>(DistMaterial.class);
        util.exportExcel(response, list, "营销素材数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:material:query')")
    @GetMapping("/{id}")
    public Result<DistMaterial> getInfo(@PathVariable Long id) {
        return Result.success(distMaterialService.getById(id));
    }

    /**
     * 为已保存的营销素材生成短时 OSS 读取地址。
     *
     * <p>历史表中保存的是公开桶稳定地址，管理端回显时不能直接依赖该地址可被浏览器访问。
     * 这里先从稳定地址解析对象键并限制到营销素材目录，再由 OSS 生成签名读取地址；签名地址
     * 只用于当前页面回显，不能回写到素材表，避免有效期结束后再次造成图片或视频加载失败。</p>
     */
    @PreAuthorize("@ss.hasPermi('dist:material:query')")
    @GetMapping("/media-preview-url")
    public Result<String> getMediaPreviewUrl(@RequestParam("objectUrl") String objectUrl) {
        String objectKey = objectStorageService.resolvePublicObjectKey(objectUrl);
        if (!objectKey.startsWith(MATERIAL_MEDIA_FOLDER + "/")) {
            throw new ServiceException("不允许读取非营销素材文件");
        }
        return Result.success(objectStorageService.createPresignedGetUrl(null, objectKey));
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
    public Result<Void> add(@RequestBody DistMaterialAdminSaveDTO saveDTO) {
        distMaterialService.addMaterial(toEntity(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:edit')")
    @Log(title = "营销素材管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@RequestBody DistMaterialAdminSaveDTO saveDTO) {
        distMaterialService.editMaterial(toEntity(saveDTO));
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
    public Result<Void> audit(@RequestBody DistMaterialAuditDTO auditDTO) {
        distMaterialService.auditMaterial(auditDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:publish')")
    @Log(title = "营销素材上架", businessType = BusinessType.UPDATE)
    @PostMapping("/publish")
    public Result<Void> publish(@RequestBody DistMaterialPublishDTO publishDTO) {
        distMaterialService.publishMaterial(publishDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:material:offline')")
    @Log(title = "营销素材下架", businessType = BusinessType.UPDATE)
    @PostMapping("/offline")
    public Result<Void> offline(@RequestBody DistMaterialOfflineDTO offlineDTO) {
        distMaterialService.offlineMaterial(offlineDTO);
        return Result.success();
    }

    private DistMaterial toEntity(DistMaterialAdminSaveDTO saveDTO) {
        DistMaterial material = new DistMaterial();
        BeanUtils.copyProperties(saveDTO, material);
        material.setMaterialType(resolveMaterialType(saveDTO.getMaterialType()));
        material.setAllowPreview(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowPreview(), "素材权限配置不合法"));
        material.setAllowSave(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowSave(), "素材权限配置不合法"));
        material.setAllowShare(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowShare(), "素材权限配置不合法"));
        return material;
    }

    private MaterialType resolveMaterialType(String code) {
        MaterialType materialType = MaterialType.getByCode(code);
        if (materialType == null) {
            throw new ServiceException("素材类型不合法");
        }
        return materialType;
    }

}
