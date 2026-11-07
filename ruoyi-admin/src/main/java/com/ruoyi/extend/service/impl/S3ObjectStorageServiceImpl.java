package com.ruoyi.extend.service.impl;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.dto.ObjectStoragePresignUploadRequest;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.entity.vo.ObjectStoragePresignUploadVo;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.service.ObjectStorageObjectMetadata;
import jakarta.annotation.PreDestroy;
import org.apache.commons.io.FilenameUtils;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriComponentsBuilder;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 基于 AWS SDK v2 的 S3 兼容对象存储实现。
 *
 * <p>实现不依赖厂商专用 SDK，腾讯云 COS 和阿里云 OSS 均通过 S3 兼容接口接入。
 * 公共与私有对象在桶级别分离；访问权限由 Bucket Policy 和预签名 URL 管理，不依赖 ACL。</p>
 */
@Service
public class S3ObjectStorageServiceImpl implements ObjectStorageService {

    private static final String DEFAULT_FOLDER = "common";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private static final String CONTENT_TYPE_DOC = "application/msword";
    private static final String CONTENT_TYPE_XLS = "application/vnd.ms-excel";
    private static final String CONTENT_TYPE_PPT = "application/vnd.ms-powerpoint";
    private static final String CONTENT_TYPE_DOCX =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String CONTENT_TYPE_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String CONTENT_TYPE_PPTX =
            "application/vnd.openxmlformats-officedocument.presentationml.presentation";
    private static final String CONTENT_TYPE_ANDROID_PACKAGE = "application/vnd.android.package-archive";

    private static final Map<String, Set<String>> EXTENSION_CONTENT_TYPES = buildExtensionContentTypes();

    private final S3ObjectStorageProperties properties;
    private final Object clientMonitor = new Object();
    /**
     * 各 provider 的客户端分别缓存，运行时切换时不会把一个存储服务的客户端用于另一 provider。
     * 连接参数在运行期保持不变，由部署环境配置提供。
     */
    private final Set<String> readyBuckets = ConcurrentHashMap.newKeySet();
    private final Map<String, S3Client> s3Clients = new ConcurrentHashMap<>();
    private final Map<String, S3Presigner> s3Presigners = new ConcurrentHashMap<>();

    public S3ObjectStorageServiceImpl(S3ObjectStorageProperties properties) {
        this.properties = properties;
    }

    @Override
    public ObjectStorageUploadVo upload(MultipartFile file, String folder, ObjectStorageAccessPolicy accessPolicy) {
        ensureServiceEnabled();
        String trustedContentType = validateFile(file);
        ObjectStorageAccessPolicy resolvedPolicy = normalizeAccessPolicy(accessPolicy);
        String bucket = resolveBucket(resolvedPolicy);
        ensureBucketExistsIfNecessary(bucket);

        String objectKey = buildObjectKey(file.getOriginalFilename(), folder);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(trustedContentType)
                .build();

        try {
            // S3 SDK 可能重试请求；每次读取都重新打开上传文件，避免复用已消费的流。
            PutObjectResponse response = getS3Client().putObject(
                    request, RequestBody.fromContentProvider(() -> {
                        try {
                            return file.getInputStream();
                        } catch (IOException exception) {
                            throw new UncheckedIOException(exception);
                        }
                    }, file.getSize(), trustedContentType));
            return buildUploadResult(bucket, objectKey, file.getOriginalFilename(), trustedContentType,
                    file.getSize(), response.eTag());
        } catch (UncheckedIOException exception) {
            throw new ServiceException("读取上传文件失败");
        } catch (SdkException exception) {
            throw storageException("对象存储上传失败", exception);
        }
    }

    @Override
    public String createPresignedGetUrl(String bucket, String objectKey) {
        return createPresignedGetUrl(bucket, objectKey, null, null);
    }

    @Override
    public ObjectStorageUploadVo putBytes(byte[] content, String objectKey, String contentType,
                                          ObjectStorageAccessPolicy accessPolicy) {
        return putBytes(content, objectKey, contentType, accessPolicy, Map.of());
    }

    @Override
    public ObjectStorageUploadVo putBytes(byte[] content, String objectKey, String contentType,
                                          ObjectStorageAccessPolicy accessPolicy,
                                          Map<String, String> metadata) {
        ensureServiceEnabled();
        if (content == null || content.length == 0 || content.length > properties.getMaxFileSizeBytes()) {
            throw new ServiceException("归档文件大小不符合对象存储限制");
        }
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        String trustedContentType = validateFileMetadata(normalizedObjectKey, contentType, content.length);
        ObjectStorageAccessPolicy resolvedPolicy = normalizeAccessPolicy(accessPolicy);
        String bucket = resolveBucket(resolvedPolicy);
        ensureBucketExistsIfNecessary(bucket);
        try {
            PutObjectResponse response = getS3Client().putObject(PutObjectRequest.builder()
                    .bucket(bucket).key(normalizedObjectKey).contentType(trustedContentType)
                    .metadata(metadata == null ? Map.of() : metadata).build(),
                RequestBody.fromBytes(content));
            return buildUploadResult(bucket, normalizedObjectKey, FilenameUtils.getName(normalizedObjectKey), trustedContentType, content.length,
                response.eTag());
        } catch (SdkException exception) {
            throw storageException("归档文件上传失败", exception);
        }
    }

    @Override
    public ObjectStorageObjectMetadata head(String bucket, String objectKey) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        ensureBucketExistsIfNecessary(resolvedBucket);
        try {
            HeadObjectResponse response = getS3Client().headObject(HeadObjectRequest.builder()
                    .bucket(resolvedBucket).key(normalizedObjectKey).build());
            ObjectStorageObjectMetadata result = new ObjectStorageObjectMetadata();
            result.setBucket(resolvedBucket);
            result.setObjectKey(normalizedObjectKey);
            result.setSize(response.contentLength() == null ? 0L : response.contentLength());
            result.setEtag(response.eTag());
            result.setContentType(response.contentType());
            result.setMetadata(response.metadata() == null ? Map.of() : response.metadata());
            return result;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) return null;
            throw storageException("查询对象元数据失败", exception);
        } catch (SdkException exception) {
            throw storageException("查询对象元数据失败", exception);
        }
    }

    @Override
    public String createPresignedPreviewUrl(String bucket, String objectKey) {
        return createPresignedGetUrl(bucket, objectKey, "inline", resolvePreviewContentType(objectKey));
    }

    @Override
    public String createPresignedDownloadUrl(String bucket, String objectKey, String fileName) {
        String safeFileName = FilenameUtils.getName(StringUtils.isBlank(fileName) ? objectKey : fileName);
        if (StringUtils.isBlank(safeFileName)) {
            safeFileName = "download";
        }
        String disposition = ContentDisposition.attachment()
                .filename(safeFileName, StandardCharsets.UTF_8)
                .build()
                .toString();
        return createPresignedGetUrl(bucket, objectKey, disposition, null);
    }

    @Override
    public Path downloadPrivateObjectToTemporaryFile(String bucket, String objectKey) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        ensureBucketExistsIfNecessary(resolvedBucket);
        return downloadObjectToTemporaryFile(resolvedBucket, normalizedObjectKey);
    }

    @Override
    public boolean exists(String bucket, String objectKey) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        ensureBucketExistsIfNecessary(resolvedBucket);
        try {
            getS3Client().headObject(HeadObjectRequest.builder().bucket(resolvedBucket).key(normalizedObjectKey).build());
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw storageException("检查对象是否存在失败", exception);
        } catch (SdkException exception) {
            throw storageException("检查对象是否存在失败", exception);
        }
    }

    private String createPresignedGetUrl(String bucket, String objectKey, String responseContentDisposition,
                                         String responseContentType) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        ensureBucketExistsIfNecessary(resolvedBucket);
        requireObjectExists(resolvedBucket, normalizedObjectKey);

        // 预览地址在签名阶段覆盖对象的下载处置方式，避免历史对象带有 attachment 元数据时
        // 即使由新窗口打开也被浏览器强制下载；普通读取地址保留原有行为供下载类场景使用。
        GetObjectRequest.Builder getObjectRequest = GetObjectRequest.builder()
                .bucket(resolvedBucket)
                .key(normalizedObjectKey);
        if (StringUtils.isNotBlank(responseContentDisposition)) {
            getObjectRequest.responseContentDisposition(responseContentDisposition);
        }
        if (StringUtils.isNotBlank(responseContentType)) {
            // 历史对象可能以 application/octet-stream 保存。仅设置 inline 仍会触发浏览器下载，
            // 因此预览场景同时按已校验扩展名覆盖响应类型；未知或不支持的扩展名不强行内联。
            getObjectRequest.responseContentType(responseContentType);
        }
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(resolveExpireSeconds(properties.getPresignGetExpireSeconds())))
                .getObjectRequest(getObjectRequest.build())
                .build();
        try {
            PresignedGetObjectRequest presignedRequest = getS3Presigner().presignGetObject(request);
            return presignedRequest.url().toString();
        } catch (SdkException exception) {
            throw storageException("生成临时访问地址失败", exception);
        }
    }

    private String resolvePreviewContentType(String objectKey) {
        String extension = FilenameUtils.getExtension(StringUtils.defaultString(objectKey)).toLowerCase(Locale.ROOT);
        Set<String> contentTypes = EXTENSION_CONTENT_TYPES.get(extension);
        return contentTypes == null || contentTypes.isEmpty() ? null : contentTypes.iterator().next();
    }

    @Override
    public String getPublicObjectUrl(String objectKey) {
        ensureServiceEnabled();
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        requireObjectExists(resolveBucket(ObjectStorageAccessPolicy.PUBLIC), normalizedObjectKey);
        return formatPublicObjectUrl(normalizedObjectKey);
    }

    @Override
    public String buildPublicObjectUrl(String objectKey) {
        ensureServiceEnabled();
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        return formatPublicObjectUrl(normalizedObjectKey);
    }

    @Override
    public String resolvePublicObjectKey(String objectUrl) {
        ensureServiceEnabled();
        return resolvePublicObjectLocation(objectUrl).objectKey();
    }

    @Override
    public Path downloadPublicObjectToTemporaryFile(String objectUrl) {
        ensureServiceEnabled();
        PublicObjectLocation location = resolvePublicObjectLocation(objectUrl);
        return downloadObjectToTemporaryFile(location.bucket(), location.objectKey());
    }

    @Override
    public Path downloadPublicObjectToTemporaryFileByKey(String objectKey) {
        ensureServiceEnabled();
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        return downloadObjectToTemporaryFile(resolveBucket(ObjectStorageAccessPolicy.PUBLIC), normalizedObjectKey);
    }

    @Override
    public ObjectStorageObjectMetadata headPublicObjectByKey(String objectKey) {
        ensureServiceEnabled();
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        String bucket = resolveBucket(ObjectStorageAccessPolicy.PUBLIC);
        ensureBucketExistsIfNecessary(bucket);

        HeadObjectResponse response = requireObjectExists(bucket, normalizedObjectKey);
        if (response.contentLength() == null || response.contentLength() <= 0
                || response.contentLength() > properties.getMaxFileSizeBytes()) {
            throw new ServiceException("媒体文件大小不符合对象存储限制");
        }

        ObjectStorageObjectMetadata metadata = new ObjectStorageObjectMetadata();
        metadata.setBucket(bucket);
        metadata.setObjectKey(normalizedObjectKey);
        metadata.setSize(response.contentLength());
        metadata.setEtag(response.eTag());
        metadata.setContentType(response.contentType());
        metadata.setMetadata(response.metadata() == null ? Map.of() : response.metadata());
        return metadata;
    }

    @Override
    public InputStream openPublicObjectStream(ObjectStorageObjectMetadata object,
                                              Long startInclusive, Long endInclusive) {
        ensureServiceEnabled();
        if (object == null || StringUtils.isBlank(object.getObjectKey())
                || !resolveBucket(ObjectStorageAccessPolicy.PUBLIC).equals(object.getBucket())) {
            throw new ServiceException("公开对象信息无效");
        }
        if (object.getSize() <= 0 || object.getSize() > properties.getMaxFileSizeBytes()) {
            throw new ServiceException("媒体文件大小不符合对象存储限制");
        }
        if ((startInclusive == null) != (endInclusive == null)
                || (startInclusive != null && (startInclusive < 0 || endInclusive < startInclusive
                || endInclusive >= object.getSize()))) {
            throw new ServiceException("公开对象字节范围无效");
        }

        String normalizedObjectKey = normalizeObjectKey(object.getObjectKey());
        ensureObjectKeyNotBlank(normalizedObjectKey);
        String bucket = resolveBucket(ObjectStorageAccessPolicy.PUBLIC);
        ensureBucketExistsIfNecessary(bucket);
        GetObjectRequest.Builder request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(normalizedObjectKey);
        if (StringUtils.isNotBlank(object.getEtag())) {
            // HEAD 与 GET 之间对象若被替换，不得把新对象的字节误配到旧元数据对应的 Content-Range。
            request.ifMatch(object.getEtag());
        }
        if (startInclusive != null) {
            request.range("bytes=" + startInclusive + "-" + endInclusive);
        }
        try {
            // ResponseInputStream 会让对象内容按需从 RustFS/COS 读取，不会先落成本地完整临时文件。
            // 调用方必须在响应完成或客户端断开时关闭该流。
            return getS3Client().getObject(request.build(), ResponseTransformer.toInputStream());
        } catch (SdkException exception) {
            throw storageException("读取公开对象失败", exception);
        }
    }

    private Path downloadObjectToTemporaryFile(String bucket, String objectKey) {
        HeadObjectResponse object = requireObjectExists(bucket, objectKey);
        if (object.contentLength() == null || object.contentLength() <= 0
                || object.contentLength() > properties.getMaxFileSizeBytes()) {
            throw new ServiceException("媒体文件大小不符合对象存储限制");
        }
        String extension = FilenameUtils.getExtension(objectKey);
        String suffix = StringUtils.isBlank(extension) ? ".media" : "." + extension;
        Path temporaryFile = null;
        try {
            temporaryFile = Files.createTempFile("ruoyi-material-", suffix);
            GetObjectRequest request = GetObjectRequest.builder().bucket(bucket).key(objectKey).build();
            // RustFS 在当前环境下与 SDK 的 toFile 响应转换器不兼容；改用响应流复制，
            // 既避免该转换器的反序列化错误，也能在 finally/调用方统一处理临时文件生命周期。
            try (ResponseInputStream<GetObjectResponse> inputStream = getS3Client().getObject(
                    request, ResponseTransformer.toInputStream())) {
                Files.copy(inputStream, temporaryFile, StandardCopyOption.REPLACE_EXISTING);
            }
            return temporaryFile;
        } catch (IOException exception) {
            deleteTemporaryFileQuietly(temporaryFile);
            throw new ServiceException("创建或写入媒体临时文件失败").setDetailMessage(exception.getMessage());
        } catch (SdkException exception) {
            deleteTemporaryFileQuietly(temporaryFile);
            throw storageException("下载媒体文件失败", exception);
        }
    }

    @Override
    public ObjectStoragePresignUploadVo createPresignedPutUrl(ObjectStoragePresignUploadRequest request) {
        ensureServiceEnabled();
        ObjectStorageAccessPolicy accessPolicy = normalizeAccessPolicy(request.getAccessPolicy());
        String contentType = validateFileMetadata(request.getFilename(), request.getContentType(), request.getSize());
        if (!properties.getDirectUploadAllowedContentTypes().contains(contentType)) {
            throw new ServiceException("该文件类型不支持前端直传，请使用普通上传接口");
        }
        String bucket = resolveBucket(accessPolicy);
        ensureBucketExistsIfNecessary(bucket);
        String objectKey = "_staging/" + buildObjectKey(request.getFilename(), request.getFolder());

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(resolveExpireSeconds(properties.getPresignPutExpireSeconds())))
                .putObjectRequest(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType(contentType)
                        .contentLength(request.getSize())
                        .build())
                .build();
        try {
            PresignedPutObjectRequest presignedRequest = getS3Presigner().presignPutObject(presignRequest);
            ObjectStoragePresignUploadVo result = new ObjectStoragePresignUploadVo();
            result.setBucket(bucket);
            result.setObjectKey(objectKey);
            result.setAccessPolicy(accessPolicy);
            result.setContentType(contentType);
            result.setSize(request.getSize());
            result.setUploadUrl(presignedRequest.url().toString());
            result.setHeaders(flattenHeaders(presignedRequest.signedHeaders()));
            return result;
        } catch (SdkException exception) {
            throw storageException("生成直传地址失败", exception);
        }
    }

    @Override
    public ObjectStorageUploadVo confirmUpload(String bucket, String objectKey,
                                               long expectedSize, String expectedContentType) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        if (!normalizedObjectKey.startsWith("_staging/")) {
            throw new ServiceException("只能确认由直传申请生成的临时对象");
        }
        HeadObjectResponse object = requireObjectExists(resolvedBucket, normalizedObjectKey);
        String normalizedExpectedContentType = normalizeContentType(expectedContentType);
        if (object.contentLength() != expectedSize
                || !normalizedExpectedContentType.equals(normalizeContentType(object.contentType()))) {
            delete(resolvedBucket, normalizedObjectKey);
            throw new ServiceException("远端对象元数据与上传申请不一致，文件已删除");
        }
        validateDirectUploadObject(resolvedBucket, normalizedObjectKey, object);
        String finalObjectKey = normalizedObjectKey.substring("_staging/".length());
        try {
            // 条件复制保证校验完成后源对象若被再次覆盖，本次确认会失败，不会把竞态内容转入正式目录。
            getS3Client().copyObject(CopyObjectRequest.builder()
                    .copySource(resolvedBucket + "/" + normalizedObjectKey)
                    .bucket(resolvedBucket)
                    .key(finalObjectKey)
                    .copySourceIfMatch(object.eTag())
                    .build());
            HeadObjectResponse finalObject = requireObjectExists(resolvedBucket, finalObjectKey);
            delete(resolvedBucket, normalizedObjectKey);
            return buildUploadResult(resolvedBucket, finalObjectKey, null, finalObject.contentType(),
                    finalObject.contentLength(), finalObject.eTag());
        } catch (SdkException exception) {
            throw storageException("确认直传对象失败", exception);
        }
    }

    @Override
    public void delete(String bucket, String objectKey) {
        ensureServiceEnabled();
        String resolvedBucket = resolveRequestedBucket(bucket);
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        try {
            // 使用同步客户端；远端确认删除成功后，业务层才应删除本地元数据。
            getS3Client().deleteObject(DeleteObjectRequest.builder().bucket(resolvedBucket).key(normalizedObjectKey).build());
        } catch (SdkException exception) {
            throw storageException("删除对象失败", exception);
        }
    }

    @Override
    public void deletePublicObjectByUrl(String objectUrl) {
        ensureServiceEnabled();
        if (StringUtils.isNotBlank(objectUrl)) {
            PublicObjectLocation location = resolvePublicObjectLocation(objectUrl);
            delete(location.bucket(), location.objectKey());
        }
    }

    private ObjectStorageUploadVo buildUploadResult(String bucket, String objectKey, String originalFilename,
                                                      String contentType, long size, String etag) {
        ObjectStorageAccessPolicy accessPolicy = resolveAccessPolicy(bucket);
        ObjectStorageUploadVo result = new ObjectStorageUploadVo();
        result.setBucket(bucket);
        result.setObjectKey(objectKey);
        result.setOriginalFilename(originalFilename);
        result.setContentType(contentType);
        result.setSize(size);
        result.setEtag(etag);
        result.setAccessPolicy(accessPolicy);
        result.setAccessUrl(accessPolicy == ObjectStorageAccessPolicy.PUBLIC
                ? formatPublicObjectUrl(objectKey)
                : createPresignedGetUrl(bucket, objectKey));
        return result;
    }

    private S3Client getS3Client() {
        String provider = properties.getActiveProvider();
        S3Client existingClient = s3Clients.get(provider);
        if (existingClient != null) {
            return existingClient;
        }
        synchronized (clientMonitor) {
            return s3Clients.computeIfAbsent(provider, ignored -> S3Client.builder()
                        .credentialsProvider(buildCredentialsProvider())
                        .endpointOverride(URI.create(properties.getEndpoint().trim()))
                        .region(Region.of(properties.getRegion().trim()))
                        .serviceConfiguration(S3Configuration.builder()
                                .pathStyleAccessEnabled(properties.isPathStyleAccessEnabled())
                                .chunkedEncodingEnabled(properties.isChunkedEncodingEnabled()).build())
                        .build());
        }
    }

    private S3Presigner getS3Presigner() {
        String provider = properties.getActiveProvider();
        S3Presigner existingPresigner = s3Presigners.get(provider);
        if (existingPresigner != null) {
            return existingPresigner;
        }
        synchronized (clientMonitor) {
            return s3Presigners.computeIfAbsent(provider, ignored -> S3Presigner.builder()
                        .credentialsProvider(buildCredentialsProvider())
                        .endpointOverride(URI.create(properties.getEndpoint().trim()))
                        .region(Region.of(properties.getRegion().trim()))
                        .serviceConfiguration(S3Configuration.builder()
                                .pathStyleAccessEnabled(properties.isPathStyleAccessEnabled())
                                .chunkedEncodingEnabled(properties.isChunkedEncodingEnabled()).build())
                        .build());
        }
    }

    private StaticCredentialsProvider buildCredentialsProvider() {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(
                properties.getAccessKey().trim(), properties.getSecretKey().trim()));
    }

    private void ensureBucketExistsIfNecessary(String bucket) {
        String providerBucket = properties.getActiveProvider() + ":" + bucket;
        if (readyBuckets.contains(providerBucket)) {
            return;
        }
        synchronized (clientMonitor) {
            if (readyBuckets.contains(providerBucket)) {
                return;
            }
            try {
                getS3Client().headBucket(HeadBucketRequest.builder().bucket(bucket).build());
                readyBuckets.add(providerBucket);
                return;
            } catch (S3Exception exception) {
                if (exception.statusCode() != 404) {
                    throw storageException("检查对象存储桶失败: " + bucket, exception);
                }
                if (!properties.isAutoCreateBucket()) {
                    throw storageException("对象存储桶不存在，请先创建并授权当前密钥访问: " + bucket, exception);
                }
            } catch (SdkException exception) {
                throw storageException("检查对象存储桶失败: " + bucket, exception);
            }

            try {
                /*
                 * RustFS 等自建 S3 服务在新环境中通常没有预置桶，首次上传时按配置自动补齐。
                 * COS 默认关闭此开关，避免后端因地域、命名规则或 CAM 权限差异误建云端桶。
                 */
                getS3Client().createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                readyBuckets.add(providerBucket);
            } catch (SdkException exception) {
                throw storageException("创建对象存储桶失败: " + bucket, exception);
            }
        }
    }

    private HeadObjectResponse requireObjectExists(String bucket, String objectKey) {
        try {
            return getS3Client().headObject(HeadObjectRequest.builder().bucket(bucket).key(objectKey).build());
        } catch (SdkException exception) {
            throw storageException("对象不存在或不可访问", exception);
        }
    }

    private String validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        String extension = FilenameUtils.getExtension(file.getOriginalFilename() == null
                ? "" : file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        String detectedContentType = detectContentType(file, extension);
        String declaredContentType = normalizeContentType(file.getContentType());
        if (StringUtils.isBlank(detectedContentType)) {
            throw new ServiceException("无法识别文件内容类型，仅允许上传图片或 PDF 文件");
        }
        if (StringUtils.isNotBlank(declaredContentType)
                && !MediaType.APPLICATION_OCTET_STREAM_VALUE.equals(declaredContentType)
                && !detectedContentType.equals(declaredContentType)) {
            throw new ServiceException("文件声明类型与文件内容不一致");
        }
        return validateFileMetadata(file.getOriginalFilename(), detectedContentType, file.getSize());
    }

    private String validateFileMetadata(String filename, String contentType, long size) {
        if (size <= 0 || size > properties.getMaxFileSizeBytes()) {
            throw new ServiceException("文件大小必须在 1 到 " + properties.getMaxFileSizeBytes() + " 字节之间");
        }
        String extension = FilenameUtils.getExtension(filename == null ? "" : filename).toLowerCase(Locale.ROOT);
        if (StringUtils.isBlank(extension) || !properties.getAllowedFileExtensions().contains(extension)) {
            throw new ServiceException("不支持的文件扩展名: " + extension);
        }
        String normalizedContentType = normalizeContentType(contentType);
        if (StringUtils.isBlank(normalizedContentType) || !properties.getAllowedContentTypes().contains(normalizedContentType)) {
            throw new ServiceException("不支持的文件类型: " + contentType);
        }
        Set<String> contentTypes = EXTENSION_CONTENT_TYPES.get(extension);
        if (contentTypes == null || !contentTypes.contains(normalizedContentType)) {
            throw new ServiceException("文件扩展名与内容类型不匹配");
        }
        return normalizedContentType;
    }

    private String detectContentType(MultipartFile file, String extension) {
        try (InputStream inputStream = new BufferedInputStream(file.getInputStream())) {
            byte[] header = inputStream.readNBytes(16);
            String fixedHeaderContentType = detectFixedHeaderContentType(header);
            if (fixedHeaderContentType != null) {
                return fixedHeaderContentType;
            }
            if (isZipHeader(header)) {
                if ("apk".equals(extension) && isAndroidPackage(file)) {
                    return CONTENT_TYPE_ANDROID_PACKAGE;
                }
                return detectOoxmlContentType(file);
            }
            if (isOle2Header(header)) {
                return switch (extension) {
                    case "doc" -> CONTENT_TYPE_DOC;
                    case "xls" -> CONTENT_TYPE_XLS;
                    case "ppt" -> CONTENT_TYPE_PPT;
                    default -> null;
                };
            }
            if ("txt".equals(extension) && isPlainText(file)) {
                return MediaType.TEXT_PLAIN_VALUE;
            }
            return null;
        } catch (IOException exception) {
            throw new ServiceException("读取上传文件失败");
        }
    }

    private String detectFixedHeaderContentType(byte[] header) {
        if (header.length >= 8 && header[0] == (byte) 0x89 && header[1] == 0x50 && header[2] == 0x4E
                && header[3] == 0x47 && header[4] == 0x0D && header[5] == 0x0A && header[6] == 0x1A
                && header[7] == 0x0A) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (header.length >= 3 && header[0] == (byte) 0xFF && header[1] == (byte) 0xD8
                && header[2] == (byte) 0xFF) {
            return MediaType.IMAGE_JPEG_VALUE;
        }
        if (header.length >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F'
                && header[3] == 'F' && header[8] == 'W' && header[9] == 'E' && header[10] == 'B'
                && header[11] == 'P') {
            return "image/webp";
        }
        // ISO Base Media File Format 的 MP4 文件在第 5 至第 8 字节包含 ftyp 标识；
        // 后续素材保存仍会由 JavaCV 实际解码，避免仅凭文件头放行伪造视频。
        if (header.length >= 8 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
            return "video/mp4";
        }
        if (header.length >= 5 && header[0] == '%' && header[1] == 'P' && header[2] == 'D'
                && header[3] == 'F' && header[4] == '-') {
            return MediaType.APPLICATION_PDF_VALUE;
        }
        return null;
    }

    private String detectOoxmlContentType(MultipartFile file) throws IOException {
        try (ZipInputStream zipInputStream = new ZipInputStream(file.getInputStream())) {
            ZipEntry entry;
            int checkedEntries = 0;
            while ((entry = zipInputStream.getNextEntry()) != null && checkedEntries++ < 2048) {
                String entryName = entry.getName();
                if (entryName.startsWith("word/")) {
                    return CONTENT_TYPE_DOCX;
                }
                if (entryName.startsWith("xl/")) {
                    return CONTENT_TYPE_XLSX;
                }
                if (entryName.startsWith("ppt/")) {
                    return CONTENT_TYPE_PPTX;
                }
            }
            return null;
        }
    }

    private boolean isPlainText(MultipartFile file) throws IOException {
        try (InputStream inputStream = file.getInputStream()) {
            byte[] sample = inputStream.readNBytes(8192);
            for (byte value : sample) {
                if (value == 0) {
                    return false;
                }
            }
            return true;
        }
    }

    private boolean isZipHeader(byte[] header) {
        return header.length >= 4 && header[0] == 'P' && header[1] == 'K'
                && (header[2] == 3 || header[2] == 5 || header[2] == 7)
                && (header[3] == 4 || header[3] == 6 || header[3] == 8);
    }

    private boolean isOle2Header(byte[] header) {
        byte[] magic = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
                (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};
        if (header.length < magic.length) {
            return false;
        }
        for (int index = 0; index < magic.length; index++) {
            if (header[index] != magic[index]) {
                return false;
            }
        }
        return true;
    }

    private void validateDirectUploadObject(String bucket, String objectKey, HeadObjectResponse object) {
        try {
            String normalizedContentType = validateFileMetadata(objectKey, object.contentType(), object.contentLength());
            if (!properties.getDirectUploadAllowedContentTypes().contains(normalizedContentType)) {
                throw new ServiceException("直传对象类型不在允许范围内");
            }
            ResponseBytes<GetObjectResponse> response = getS3Client().getObject(
                    GetObjectRequest.builder().bucket(bucket).key(objectKey).range("bytes=0-15").build(),
                    ResponseTransformer.toBytes());
            String detectedContentType = detectFixedHeaderContentType(response.asByteArray());
            if (!normalizedContentType.equals(detectedContentType)) {
                throw new ServiceException("直传对象的实际内容与声明类型不一致");
            }
        } catch (ServiceException exception) {
            delete(bucket, objectKey);
            throw exception;
        } catch (SdkException exception) {
            throw storageException("校验直传对象内容失败", exception);
        }
    }

    private String buildObjectKey(String originalFilename, String folder) {
        String extension = FilenameUtils.getExtension(originalFilename == null ? "" : originalFilename)
                .toLowerCase(Locale.ROOT);
        String normalizedFolder = normalizeFolder(folder);
        String fileId = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        // 技师证明以用户 ID 目录隔离，申请审核和历史材料回溯都以账号为边界，不再按日期拆分。
        if (normalizedFolder.startsWith("technician-certificate/")) {
            return normalizedFolder + "/" + fileId;
        }
        return normalizedFolder + "/" + LocalDate.now().format(DATE_FORMATTER) + "/" + fileId;
    }

    /** APK 使用 ZIP 容器；检查 AndroidManifest.xml，避免把任意 ZIP 文件当作安装包接收。 */
    private boolean isAndroidPackage(MultipartFile file) throws IOException {
        try (ZipInputStream zipInputStream = new ZipInputStream(file.getInputStream())) {
            ZipEntry entry;
            int checkedEntries = 0;
            while ((entry = zipInputStream.getNextEntry()) != null && checkedEntries++ < 10000) {
                if ("AndroidManifest.xml".equals(entry.getName())) {
                    return true;
                }
            }
            return false;
        }
    }

    private String normalizeFolder(String folder) {
        if (StringUtils.isBlank(folder)) {
            return DEFAULT_FOLDER;
        }
        List<String> segments = new ArrayList<>();
        for (String rawSegment : folder.trim().replace("\\", "/").split("/")) {
            String segment = StringUtils.trim(rawSegment);
            if (StringUtils.isBlank(segment)) {
                continue;
            }
            if (".".equals(segment) || "..".equals(segment) || !segment.matches("[A-Za-z0-9_-]+")) {
                throw new ServiceException("folder 仅允许英文、数字、下划线和连字符");
            }
            segments.add(segment);
        }
        return segments.isEmpty() ? DEFAULT_FOLDER : String.join("/", segments);
    }

    private String formatPublicObjectUrl(String objectKey) {
        List<String> segments = splitObjectKeySegments(objectKey);
        return UriComponentsBuilder.fromHttpUrl(resolvePublicUrlPrefix())
                .pathSegment(segments.toArray(new String[0])).build().toUriString();
    }

    /** 将公开桶的稳定 URL 反解为受控对象键，避免业务服务被用作 SSRF 下载器。 */
    private PublicObjectLocation resolvePublicObjectLocation(String objectUrl) {
        if (StringUtils.isBlank(objectUrl)) {
            throw new ServiceException("公开媒体地址不能为空");
        }
        String publicUrlPrefix = resolvePublicUrlPrefix() + "/";
        String legacyPublicUrlPrefix = trimTrailingSlash(properties.getEndpoint()) + "/"
                + properties.getPublicBucket().trim() + "/";
        String matchedPrefix = objectUrl.startsWith(publicUrlPrefix) ? publicUrlPrefix
                : objectUrl.startsWith(legacyPublicUrlPrefix) ? legacyPublicUrlPrefix : null;
        if (matchedPrefix == null) {
            throw new ServiceException("对象地址不属于当前公开文件桶");
        }
        // 升级前已保存的 localhost:9000 地址仍可被日志提交接口识别，避免历史附件被配置切换阻断。
        String objectKey = objectUrl.substring(matchedPrefix.length());
        int queryIndex = objectKey.indexOf('?');
        if (queryIndex >= 0) {
            objectKey = objectKey.substring(0, queryIndex);
        }
        objectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(objectKey);
        return new PublicObjectLocation(resolveBucket(ObjectStorageAccessPolicy.PUBLIC), objectKey);
    }

    private String resolvePublicUrlPrefix() {
        String baseUrl = StringUtils.isNotBlank(properties.getPublicUrlPrefix())
                ? properties.getPublicUrlPrefix().trim()
                : trimTrailingSlash(properties.getEndpoint()) + "/" + properties.getPublicBucket().trim();
        return trimTrailingSlash(baseUrl);
    }

    private Map<String, String> flattenHeaders(Map<String, List<String>> signedHeaders) {
        Map<String, String> headers = new LinkedHashMap<>();
        signedHeaders.forEach((name, values) -> {
            // Host 和 Content-Length 都由浏览器自动生成，客户端脚本不能主动设置。
            if (!"host".equalsIgnoreCase(name) && !"content-length".equalsIgnoreCase(name)) {
                headers.put(name, String.join(",", values));
            }
        });
        return headers;
    }

    private ObjectStorageAccessPolicy normalizeAccessPolicy(ObjectStorageAccessPolicy accessPolicy) {
        return accessPolicy == null ? ObjectStorageAccessPolicy.PUBLIC : accessPolicy;
    }

    private String resolveBucket(ObjectStorageAccessPolicy accessPolicy) {
        String bucket = accessPolicy == ObjectStorageAccessPolicy.PRIVATE
                ? properties.getPrivateBucket() : properties.getPublicBucket();
        if (StringUtils.isBlank(bucket)) {
            throw new ServiceException(accessPolicy == ObjectStorageAccessPolicy.PRIVATE
                    ? "未配置私有文件桶" : "未配置公开文件桶");
        }
        return bucket.trim();
    }

    private String resolveRequestedBucket(String bucket) {
        String resolvedBucket = StringUtils.isBlank(bucket) ? resolveBucket(ObjectStorageAccessPolicy.PUBLIC) : bucket.trim();
        resolveAccessPolicy(resolvedBucket);
        return resolvedBucket;
    }

    private ObjectStorageAccessPolicy resolveAccessPolicy(String bucket) {
        if (bucket.equals(resolveBucket(ObjectStorageAccessPolicy.PUBLIC))) {
            return ObjectStorageAccessPolicy.PUBLIC;
        }
        if (StringUtils.isNotBlank(properties.getPrivateBucket())
                && bucket.equals(resolveBucket(ObjectStorageAccessPolicy.PRIVATE))) {
            return ObjectStorageAccessPolicy.PRIVATE;
        }
        throw new ServiceException("不允许访问未配置的对象存储桶");
    }

    private String normalizeObjectKey(String objectKey) {
        if (objectKey == null) {
            return null;
        }
        String normalized = objectKey.trim().replace("\\", "/");
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.contains("../") || normalized.equals("..")) {
            throw new ServiceException("objectKey 不合法");
        }
        return normalized;
    }

    private List<String> splitObjectKeySegments(String objectKey) {
        String normalizedObjectKey = normalizeObjectKey(objectKey);
        ensureObjectKeyNotBlank(normalizedObjectKey);
        List<String> segments = new ArrayList<>();
        for (String segment : normalizedObjectKey.split("/")) {
            if (StringUtils.isNotBlank(segment)) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private String normalizeContentType(String contentType) {
        if (StringUtils.isBlank(contentType)) {
            return null;
        }
        String normalized = contentType.substring(0, contentType.indexOf(';') >= 0
                ? contentType.indexOf(';') : contentType.length()).trim().toLowerCase(Locale.ROOT);
        return "image/jpg".equals(normalized) ? MediaType.IMAGE_JPEG_VALUE : normalized;
    }

    private void ensureServiceEnabled() {
        if (!properties.isEnabled()) {
            throw new ServiceException("对象存储服务未启用");
        }
        String provider = properties.getActiveProvider();
        if (StringUtils.isBlank(properties.getEndpoint()) || StringUtils.isBlank(properties.getAccessKey())
                || StringUtils.isBlank(properties.getSecretKey()) || StringUtils.isBlank(properties.getRegion())) {
            if (S3ObjectStorageProperties.PROVIDER_OSS.equals(provider)) {
                throw new ServiceException("阿里云 OSS 配置不完整，请检查 endpoint、region、AccessKey ID 和 AccessKey Secret");
            }
            throw new ServiceException("对象存储 S3 配置不完整");
        }
        if (S3ObjectStorageProperties.PROVIDER_OSS.equals(provider)
                && (StringUtils.isBlank(properties.getPublicBucket())
                || StringUtils.isBlank(properties.getPrivateBucket()))) {
            throw new ServiceException("阿里云 OSS 配置不完整，请分别配置公开文件桶和私有文件桶");
        }
        String publicBucket = resolveBucket(ObjectStorageAccessPolicy.PUBLIC);
        if (StringUtils.isNotBlank(properties.getPrivateBucket()) && publicBucket.equals(properties.getPrivateBucket().trim())
                && !properties.isAllowSharedBucket()) {
            throw new ServiceException("公开文件桶和私有文件桶不能使用同一个桶；如确需共用，请显式开启 allow-shared-bucket");
        }
    }

    private void ensureObjectKeyNotBlank(String objectKey) {
        if (StringUtils.isBlank(objectKey)) {
            throw new ServiceException("objectKey 不能为空");
        }
    }

    private void deleteTemporaryFileQuietly(Path temporaryFile) {
        if (temporaryFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException ignored) {
            // 下载失败时优先保留原始存储异常；临时目录会由系统后续回收。
        }
    }

    private record PublicObjectLocation(String bucket, String objectKey) {
    }

    private long resolveExpireSeconds(long configuredSeconds) {
        return Math.max(60L, configuredSeconds);
    }

    private ServiceException storageException(String message, SdkException exception) {
        if (exception instanceof S3Exception s3Exception && s3Exception.awsErrorDetails() != null
                && StringUtils.isNotBlank(s3Exception.awsErrorDetails().errorMessage())) {
            return new ServiceException(message + ": " + s3Exception.awsErrorDetails().errorMessage());
        }
        return new ServiceException(message + ": " + exception.getMessage());
    }

    private static Map<String, Set<String>> buildExtensionContentTypes() {
        Map<String, Set<String>> mappings = new HashMap<>();
        mappings.put("jpg", Set.of(MediaType.IMAGE_JPEG_VALUE));
        mappings.put("jpeg", Set.of(MediaType.IMAGE_JPEG_VALUE));
        mappings.put("png", Set.of(MediaType.IMAGE_PNG_VALUE));
        mappings.put("webp", Set.of("image/webp"));
        mappings.put("mp4", Set.of("video/mp4"));
        mappings.put("pdf", Set.of(MediaType.APPLICATION_PDF_VALUE));
        mappings.put("txt", Set.of(MediaType.TEXT_PLAIN_VALUE));
        mappings.put("doc", Set.of(CONTENT_TYPE_DOC));
        mappings.put("xls", Set.of(CONTENT_TYPE_XLS));
        mappings.put("ppt", Set.of(CONTENT_TYPE_PPT));
        mappings.put("docx", Set.of(CONTENT_TYPE_DOCX));
        mappings.put("xlsx", Set.of(CONTENT_TYPE_XLSX));
        mappings.put("pptx", Set.of(CONTENT_TYPE_PPTX));
        mappings.put("apk", Set.of(CONTENT_TYPE_ANDROID_PACKAGE));
        return Map.copyOf(mappings);
    }

    private String trimTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    @PreDestroy
    public void destroy() {
        s3Presigners.values().forEach(S3Presigner::close);
        s3Clients.values().forEach(S3Client::close);
    }
}
