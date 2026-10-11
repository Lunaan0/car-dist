package com.ruoyi.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistServiceTechnicianSkill;
import com.ruoyi.server.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.server.entity.dto.ServiceTechnicianSkillApplyDTO;
import com.ruoyi.server.mapper.DistServiceTechnicianSkillMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

/**
 * 技师技能证明的私有存储与访问控制。
 *
 * <p>业务表只保存对象键，不保存临时签名 URL。对象键必须位于当前 App 账户的目录下，
 * 从而阻止申请人引用其他账户的材料。后台查看时还会校验对象键确实属于指定技能记录。</p>
 */
@Service
@RequiredArgsConstructor
public class ServiceTechnicianCertificateService {

    private static final String FOLDER = "technician-certificate";

    private final ObjectStorageService objectStorageService;
    private final S3ObjectStorageProperties objectStorageProperties;
    private final DistServiceTechnicianSkillMapper technicianSkillMapper;
    private final ObjectMapper objectMapper;

    public ObjectStorageUploadVo upload(Long userId, MultipartFile file) {
        return objectStorageService.upload(file, folderOf(userId), ObjectStorageAccessPolicy.PRIVATE);
    }

    /**
     * 在写入技能申请前校验每一个材料。除了目录归属外，主动生成一次签名 URL 用于确认
     * 私有对象真实存在，避免客户端构造不存在的 objectKey 进入待审数据。
     */
    public void validateApplicationCertificates(Long userId, ServiceTechnicianApplyDTO dto) {
        if (dto == null || dto.getSkills() == null) {
            throw new ServiceException("技能申请不能为空");
        }
        for (ServiceTechnicianSkillApplyDTO skill : dto.getSkills()) {
            forEachOwnedObjectKey(userId, skill == null ? null : skill.getCertificateUrls(), this::verifyPrivateObjectExists);
        }
    }

    /** 当前申请人只能查看自己目录内的私有材料。 */
    public String getMyCertificateUrl(Long userId, String objectKey) {
        requireOwnedObjectKey(userId, objectKey);
        return privatePresign(objectKey);
    }

    /**
     * 将本人上传的证明文件下载到后端临时目录，供 App 通过带登录态的业务接口预览。
     * 不把 S3 预签名 URL 直接交给 App，避免签名地址中的存储内网主机无法被手机访问。
     */
    public Path getMyCertificatePreviewFile(Long userId, String objectKey) {
        requireOwnedObjectKey(userId, objectKey);
        return objectStorageService.downloadPrivateObjectToTemporaryFile(
            objectStorageProperties.getPrivateBucket(), objectKey);
    }

    /** 后台只能为该技师、该技能记录实际引用的材料生成访问地址。 */
    public String getManageCertificateUrl(Long technicianId, Long skillId, String objectKey) {
        DistServiceTechnicianSkill skill = technicianSkillMapper.selectOne(new LambdaQueryWrapper<DistServiceTechnicianSkill>()
            .eq(DistServiceTechnicianSkill::getId, skillId)
            .eq(DistServiceTechnicianSkill::getTechnicianId, technicianId)
            .eq(DistServiceTechnicianSkill::getDelFlag, "0"));
        if (skill == null || !containsObjectKey(skill.getCertificateUrls(), objectKey)) {
            throw new ServiceException("证明材料不存在或不属于该技能申请");
        }
        return privatePresign(objectKey);
    }

    private void verifyPrivateObjectExists(String objectKey) {
        privatePresign(objectKey);
    }

    private String privatePresign(String objectKey) {
        return objectStorageService.createPresignedGetUrl(objectStorageProperties.getPrivateBucket(), objectKey);
    }

    private void forEachOwnedObjectKey(Long userId, String raw, java.util.function.Consumer<String> consumer) {
        JsonNode root = parseMaterialArray(raw);
        if (root.isEmpty() || root.size() > 3) {
            throw new ServiceException("每项技能的证明材料数量须为 1 到 3 个");
        }
        for (JsonNode item : root) {
            if (!item.isObject() || !item.hasNonNull("objectKey") || !item.get("objectKey").isTextual()) {
                throw new ServiceException("证明材料必须使用包含 objectKey 的标准格式提交");
            }
            String objectKey = item.get("objectKey").asText().trim();
            requireOwnedObjectKey(userId, objectKey);
            consumer.accept(objectKey);
        }
    }

    private boolean containsObjectKey(String raw, String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return false;
        }
        try {
            JsonNode root = parseMaterialArray(raw);
            for (JsonNode item : root) {
                if (item.isObject() && item.hasNonNull("objectKey") && objectKey.equals(item.get("objectKey").asText())) {
                    return true;
                }
            }
            return false;
        } catch (ServiceException exception) {
            return false;
        }
    }

    private JsonNode parseMaterialArray(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ServiceException("每项技能均需上传证明材料");
        }
        try {
            JsonNode root = objectMapper.readTree(raw);
            if (!root.isArray()) {
                throw new ServiceException("证明材料格式不正确");
            }
            return root;
        } catch (ServiceException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ServiceException("证明材料格式不正确");
        }
    }

    private void requireOwnedObjectKey(Long userId, String objectKey) {
        if (userId == null || userId <= 0 || objectKey == null || objectKey.isBlank()
            || !objectKey.startsWith(folderOf(userId) + "/")) {
            throw new ServiceException("证明材料必须由当前账号上传");
        }
    }

    private String folderOf(Long userId) {
        if (userId == null || userId <= 0) {
            throw new ServiceException("当前账号无效");
        }
        return FOLDER + "/" + userId;
    }
}
