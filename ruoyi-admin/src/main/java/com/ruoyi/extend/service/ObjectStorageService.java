package com.ruoyi.extend.service;

import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.springframework.web.multipart.MultipartFile;

/** 业务层使用的对象存储抽象。 */
public interface ObjectStorageService {

    ObjectStorageUploadVo upload(MultipartFile file, String folder, ObjectStorageAccessPolicy accessPolicy);

    String createPresignedGetUrl(String bucket, String objectKey);

    ObjectStoragePresignUploadVo createPresignedPutUrl(ObjectStoragePresignUploadRequest request);

    ObjectStorageUploadVo confirmUpload(String bucket, String objectKey, long expectedSize, String expectedContentType);

    /**
     * 删除对象前，调用方必须先完成自身业务记录的归属和权限校验，避免按对象键越权删除。
     */
    void delete(String bucket, String objectKey);

    /** 删除由当前公开桶生成的稳定访问地址。 */
    void deletePublicObjectByUrl(String objectUrl);
}
