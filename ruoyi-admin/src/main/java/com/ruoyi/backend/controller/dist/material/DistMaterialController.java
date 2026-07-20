package com.ruoyi.backend.controller.dist.material;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.backend.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.backend.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.service.IDistMaterialService;
import com.ruoyi.backend.utils.EnumUtils;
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
     * 新增或编辑素材时再由 JavaCV 读取该对象的实际尺寸或时长。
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
        material.setAllowPreview(resolvePowerStatus(saveDTO.getAllowPreview()));
        material.setAllowSave(resolvePowerStatus(saveDTO.getAllowSave()));
        material.setAllowShare(resolvePowerStatus(saveDTO.getAllowShare()));
        material.setAllowGenerate(resolvePowerStatus(saveDTO.getAllowGenerate()));
        return material;
    }

    private MaterialType resolveMaterialType(String code) {
        MaterialType materialType = MaterialType.getByCode(code);
        if (materialType == null) {
            throw new ServiceException("素材类型不合法");
        }
        return materialType;
    }

    private CommonPowerStatus resolvePowerStatus(Integer code) {
        if (code == null) {
            return null;
        }
        CommonPowerStatus status = EnumUtils.getByCode(CommonPowerStatus.class, code);
        if (status == null) {
            throw new ServiceException("素材权限配置不合法");
        }
        return status;
    }
}
