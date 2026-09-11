package com.ruoyi.extend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.config.S3ObjectStorageProperties;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import org.apache.commons.io.FilenameUtils;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 将 App 的固定 figma 资源迁移到当前激活的对象存储提供方。 */
@Service
public class AppStaticAssetsMigrationService {
    private static final String OBJECT_PREFIX = "app-static/figma-assets/";
    private static final List<String> ALLOWED_EXTENSIONS = List.of("png", "jpg", "jpeg", "webp", "gif");
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png", "jpg", "image/jpeg", "jpeg", "image/jpeg",
            "webp", "image/webp", "gif", "image/gif");

    private final ObjectStorageService objectStorageService;
    private final ObjectMapper objectMapper;
    private final S3ObjectStorageProperties properties;

    public AppStaticAssetsMigrationService(ObjectStorageService objectStorageService, ObjectMapper objectMapper,
                                           S3ObjectStorageProperties properties) {
        this.objectStorageService = objectStorageService;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public MigrationSummary migrate(Path sourceDir, Path outputDir, boolean execute,
                                    boolean overwrite, int maxAttempts) {
        if (sourceDir == null || !Files.isDirectory(sourceDir)) {
            throw new ServiceException("source-dir 必须是存在的目录: " + sourceDir);
        }
        if (maxAttempts < 1 || maxAttempts > 20) {
            throw new ServiceException("retry 必须在 1 到 20 之间");
        }
        try {
            Files.createDirectories(outputDir);
            List<MigrationRecord> records = loadManifest(outputDir.resolve("manifest.json"));
            Map<String, MigrationRecord> byRelativePath = new HashMap<>();
            records.forEach(record -> byRelativePath.put(record.relativePath, record));
            Path sourceRoot = sourceDir.toAbsolutePath().normalize();
            Path realSourceRoot = sourceRoot.toRealPath();
            List<Path> files;
            try (var stream = Files.walk(sourceRoot)) {
                files = stream.filter(Files::isRegularFile)
                        .sorted(Comparator.comparing(path -> sourceRoot.relativize(path).toString()))
                        .toList();
            }
            MigrationSummary summary = new MigrationSummary();
            for (Path file : files) {
                MigrationRecord record = migrateOne(file, sourceRoot, realSourceRoot, byRelativePath, execute, overwrite, maxAttempts);
                byRelativePath.put(record.relativePath, record);
                writeManifest(outputDir, new ArrayList<>(byRelativePath.values()));
                summary.accept(record);
            }
            writeManifest(outputDir, new ArrayList<>(byRelativePath.values()));
            writeLog(outputDir.resolve("migration.log"), summary, execute);
            return summary;
        } catch (IOException exception) {
            throw new ServiceException("扫描或写入迁移清单失败").setDetailMessage(exception.getMessage());
        }
    }

    private MigrationRecord migrateOne(Path file, Path sourceDir, Path realSourceRoot,
                                       Map<String, MigrationRecord> existing,
                                       boolean execute, boolean overwrite, int maxAttempts) {
        MigrationRecord record = new MigrationRecord();
        record.localPath = file.toAbsolutePath().normalize().toString();
            record.relativePath = normalizeRelativePath(sourceDir.relativize(file));
            record.objectKey = OBJECT_PREFIX + record.relativePath;
            record.provider = properties.getActiveProvider();
            record.bucket = properties.getPublicBucket();
        record.startedAt = Instant.now().toString();
        try {
            record.contentType = contentType(record.relativePath);
            validatePath(record.relativePath, file, realSourceRoot);
            record.size = Files.size(file);
            record.sha256 = sha256(Files.readAllBytes(file));
            MigrationRecord prior = existing.get(record.relativePath);
            if (!execute && prior != null && record.sha256.equals(prior.sha256) && record.size == prior.size
                    && record.objectKey.equals(prior.objectKey) && "UPLOADED".equals(prior.status)) {
                record.status = "SKIPPED";
                record.etag = prior.etag;
                record.attempts = 0;
                return finish(record, null);
            }
            if (execute) {
                ObjectStorageObjectMetadata remote = objectStorageService.head(null, record.objectKey);
                if (remote != null && !overwrite) {
                    String remoteHash = remote.getMetadata().get("sha256");
                    if (record.sha256.equalsIgnoreCase(remoteHash) && record.size == remote.getSize()) {
                        record.status = "SKIPPED";
                        record.bucket = remote.getBucket();
                        record.etag = remote.getEtag();
                        return finish(record, null);
                    }
                    record.status = "CONFLICT";
                    record.bucket = remote.getBucket();
                    return finish(record, "远端对象已存在且哈希不一致，使用 --overwrite 明确覆盖");
                }
                byte[] bytes = Files.readAllBytes(file);
                Exception last = null;
                for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                    record.attempts = attempt;
                    try {
                        ObjectStorageUploadVo uploaded = objectStorageService.putBytes(bytes, record.objectKey,
                                record.contentType, ObjectStorageAccessPolicy.PUBLIC,
                                Map.of("sha256", record.sha256));
                        record.bucket = uploaded.getBucket();
                        record.etag = uploaded.getEtag();
                        record.status = "UPLOADED";
                        last = null;
                        break;
                    } catch (RuntimeException exception) {
                        last = exception;
                        if (attempt < maxAttempts) {
                            try { Thread.sleep(Math.min(1000L * (1L << (attempt - 1)), 8000L)); }
                            catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                }
                if (last != null) throw last;
            } else {
                record.status = "DRY_RUN";
            }
            return finish(record, null);
        } catch (Exception exception) {
            record.status = "FAILED";
            return finish(record, safeMessage(exception));
        }
    }

    private void validatePath(String relativePath, Path file, Path realSourceRoot) throws IOException {
        if (relativePath.isBlank() || relativePath.contains("..") || relativePath.contains("\\") || relativePath.startsWith("/")) {
            throw new ServiceException("非法资源路径: " + relativePath);
        }
        Path realFile = file.toRealPath();
        if (!realFile.startsWith(realSourceRoot) || realFile.equals(realSourceRoot)) {
            throw new ServiceException("静态资源路径超出 source-dir: " + relativePath);
        }
        String extension = FilenameUtils.getExtension(relativePath).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) throw new ServiceException("不支持的静态资源扩展名: " + extension);
        long size = Files.size(file);
        if (size <= 0) throw new ServiceException("静态资源不能为空: " + relativePath);
        if (size > properties.getMaxFileSizeBytes()) throw new ServiceException("静态资源超过大小限制: " + relativePath);
    }

    private String normalizeRelativePath(Path path) {
        return path.toString().replace('\\', '/');
    }

    private String contentType(String path) {
        String type = CONTENT_TYPES.get(FilenameUtils.getExtension(path).toLowerCase(Locale.ROOT));
        if (type == null) throw new ServiceException("无法识别静态资源类型: " + path);
        return type;
    }

    private String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest) result.append(String.format("%02x", value));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("JRE 不支持 SHA-256", exception);
        }
    }

    private MigrationRecord finish(MigrationRecord record, String error) {
        record.error = error;
        record.finishedAt = Instant.now().toString();
        return record;
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null) return exception.getClass().getSimpleName();
        return message
                .replaceAll("(?i)(secret|access.?key|session.?token|signature|credential)[^,;\\s]*", "$1=[REDACTED]")
                .replaceAll("(?i)https?://[^\\s]+", "[URL_REDACTED]");
    }

    private List<MigrationRecord> loadManifest(Path manifest) throws IOException {
        if (!Files.exists(manifest)) return new ArrayList<>();
        return objectMapper.readValue(Files.readString(manifest, StandardCharsets.UTF_8),
                objectMapper.getTypeFactory().constructCollectionType(List.class, MigrationRecord.class));
    }

    private void writeManifest(Path outputDir, List<MigrationRecord> records) throws IOException {
        records.sort(Comparator.comparing(record -> record.relativePath));
        Path json = outputDir.resolve("manifest.json");
        Path temp = outputDir.resolve("manifest.json.tmp");
        Files.writeString(temp, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(records), StandardCharsets.UTF_8);
        try {
            Files.move(temp, json, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
            Files.move(temp, json, StandardCopyOption.REPLACE_EXISTING);
        }
        StringBuilder csv = new StringBuilder("localPath,relativePath,objectKey,bucket,provider,accessPolicy,contentType,size,sha256,etag,status,attempts,error,startedAt,finishedAt\n");
        for (MigrationRecord record : records) csv.append(record.toCsv()).append('\n');
        Path csvTemp = outputDir.resolve("manifest.csv.tmp");
        Path csvPath = outputDir.resolve("manifest.csv");
        Files.writeString(csvTemp, csv.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(csvTemp, csvPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
            Files.move(csvTemp, csvPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void writeLog(Path path, MigrationSummary summary, boolean execute) throws IOException {
        Files.writeString(path, "mode=" + (execute ? "execute" : "dry-run") + " at=" + Instant.now()
                + " total=" + summary.total + " uploaded=" + summary.uploaded + " skipped=" + summary.skipped
                + " failed=" + summary.failed + " conflicts=" + summary.conflicts + System.lineSeparator(),
                StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
    }

    public static class MigrationRecord {
        public String localPath, relativePath, objectKey, bucket, provider = "active", accessPolicy = "PUBLIC";
        public String contentType, sha256, etag, status, error, startedAt, finishedAt;
        public long size;
        public int attempts;
        String toCsv() { return String.join(",", csv(localPath), csv(relativePath), csv(objectKey), csv(bucket), csv(provider), csv(accessPolicy), csv(contentType), Long.toString(size), csv(sha256), csv(etag), csv(status), Integer.toString(attempts), csv(error), csv(startedAt), csv(finishedAt)); }
        private static String csv(String value) { if (value == null) return ""; return "\"" + value.replace("\"", "\"\"") + "\""; }
    }

    public static class MigrationSummary {
        public int total, uploaded, skipped, failed, conflicts;
        void accept(MigrationRecord record) { total++; switch (record.status) { case "UPLOADED" -> uploaded++; case "SKIPPED" -> skipped++; case "CONFLICT" -> conflicts++; case "FAILED" -> failed++; default -> { } } }
        public boolean hasFailures() { return failed > 0 || conflicts > 0; }
    }
}
