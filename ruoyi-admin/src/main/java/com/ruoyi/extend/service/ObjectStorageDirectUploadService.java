package com.ruoyi.extend.service;

import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;

/** App 前端直传申请与确认服务。 */
public interface ObjectStorageDirectUploadService {

    ObjectStoragePresignUploadVo createUploadUrl(ObjectStoragePresignUploadRequest request, Long distUserId);

    ObjectStorageUploadVo confirmUpload(String bucket, String objectKey, Long distUserId);
}
