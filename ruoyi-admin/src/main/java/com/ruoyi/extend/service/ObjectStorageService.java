package com.ruoyi.extend.service;

import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Map;

/** 业务层使用的对象存储抽象。 */
public interface ObjectStorageService {

    ObjectStorageUploadVo upload(MultipartFile file, String folder, ObjectStorageAccessPolicy accessPolicy);

    /**
     * 服务端生成的合同、报表等二进制文件不能绕行成 MultipartFile。
     * 调用方必须提供可信的文件名和内容类型，并按照业务归属选择访问策略。
     */
    ObjectStorageUploadVo putBytes(byte[] content, String objectKey, String contentType,
                                   ObjectStorageAccessPolicy accessPolicy);

    /** 上传带有审计元数据的对象。旧调用继续使用上面的便捷方法。 */
    default ObjectStorageUploadVo putBytes(byte[] content, String objectKey, String contentType,
                                           ObjectStorageAccessPolicy accessPolicy,
                                           Map<String, String> metadata) {
        return putBytes(content, objectKey, contentType, accessPolicy);
    }

    /** 查询对象元数据，供迁移任务执行幂等校验。 */
    ObjectStorageObjectMetadata head(String bucket, String objectKey);

    String createPresignedGetUrl(String bucket, String objectKey);

    /**
     * 返回用于浏览器预览的短时私有读取地址。实现需覆盖对象历史元数据中的 attachment 处置方式，
     * 使图片、PDF 等浏览器支持的文件直接打开，而不是因上传时的下载标记被强制保存。
     */
    String createPresignedPreviewUrl(String bucket, String objectKey);

    /**
     * 生成私有对象的短时下载地址，并以附件形式响应。
     * 文件名由服务端作为响应头参数写入签名，避免浏览器直接展示文件或使用对象键作为下载名称。
     * 调用方仍需在调用前完成对象归属与访问权限校验。
     */
    String createPresignedDownloadUrl(String bucket, String objectKey, String fileName);

    /**
     * 将私有对象下载到受控临时文件，供应用服务在完成业务权限校验后代理预览。
     * 调用方必须在响应完成或异常时删除返回的临时文件。
     */
    Path downloadPrivateObjectToTemporaryFile(String bucket, String objectKey);

    /**
     * 检查受控对象是否仍存在。仅在业务已完成对象归属校验后调用；对象不存在时返回 false，
     * 存储服务不可用或无访问权限等其他异常仍应向上抛出，不能伪装成文件丢失。
     */
    boolean exists(String bucket, String objectKey);

    /**
     * 返回公开对象的稳定代理读取地址。业务表仍只保存 objectKey，客户端通过应用服务读取 OSS，
     * 不直接暴露本机或内网 S3 端点。
     */
    String getPublicObjectUrl(String objectKey);

    /**
     * 根据公开对象键构造访问地址但不查询对象是否存在，供列表等批量回显场景使用，避免逐条执行对象存储 HEAD 请求。
     */
    String buildPublicObjectUrl(String objectKey);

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

    /**
     * 查询公开对象元数据并校验其大小，供流式读取前确定响应长度、内容类型和 ETag。
     */
    ObjectStorageObjectMetadata headPublicObjectByKey(String objectKey);

    /**
     * 打开已校验的公开对象流；startInclusive/endInclusive 必须同时为空或同时提供，且结束位置为闭区间。
     * 调用方负责关闭返回的流。全量读取时两个范围参数均传 null。
     */
    InputStream openPublicObjectStream(ObjectStorageObjectMetadata object,
                                       Long startInclusive, Long endInclusive);

    ObjectStoragePresignUploadVo createPresignedPutUrl(ObjectStoragePresignUploadRequest request);

    ObjectStorageUploadVo confirmUpload(String bucket, String objectKey, long expectedSize, String expectedContentType);

    /**
     * 删除对象前，调用方必须先完成自身业务记录的归属和权限校验，避免按对象键越权删除。
     */
    void delete(String bucket, String objectKey);

    /** 删除由当前公开桶生成的稳定访问地址。 */
    void deletePublicObjectByUrl(String objectUrl);
}
