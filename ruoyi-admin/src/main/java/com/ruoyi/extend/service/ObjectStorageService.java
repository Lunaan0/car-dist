package com.ruoyi.extend.service;

import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

/** 业务层使用的对象存储抽象。 */
public interface ObjectStorageService {

    ObjectStorageUploadVo upload(MultipartFile file, String folder, ObjectStorageAccessPolicy accessPolicy);

    String createPresignedGetUrl(String bucket, String objectKey);

    /**
     * 返回公开对象的稳定代理读取地址。业务表仍只保存 objectKey，客户端通过应用服务读取 OSS，
     * 不直接暴露本机或内网 S3 端点。
     */
    String getPublicObjectUrl(String objectKey);

    /**
     * 从公开桶稳定访问地址中解析对象键。业务接口应先按自身目录和资源归属校验该对象键，
     * 再生成短时读取地址，不能把前端传入的任意 URL 直接作为浏览器回显地址。
     */
    String resolvePublicObjectKey(String objectUrl);

    /**
     * 将当前公开文件桶中的稳定访问地址下载到本地临时文件。
     * 调用方负责在使用完毕后删除返回文件，禁止把任意外部 URL 作为服务端下载目标。
     */
    Path downloadPublicObjectToTemporaryFile(String objectUrl);

    /**
     * 按公共桶对象键下载文件。公开读取接口使用该方法，避免先拼接 OSS 内网地址再反解，
     * 从而允许业务服务通过自身域名向客户端代理返回公共文件。
     */
    Path downloadPublicObjectToTemporaryFileByKey(String objectKey);

    ObjectStoragePresignUploadVo createPresignedPutUrl(ObjectStoragePresignUploadRequest request);

    ObjectStorageUploadVo confirmUpload(String bucket, String objectKey, long expectedSize, String expectedContentType);

    /**
     * 删除对象前，调用方必须先完成自身业务记录的归属和权限校验，避免按对象键越权删除。
     */
    void delete(String bucket, String objectKey);

    /** 删除由当前公开桶生成的稳定访问地址。 */
    void deletePublicObjectByUrl(String objectUrl);
}
