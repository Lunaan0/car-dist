package com.ruoyi.extend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.vo.AppMapDistanceVo;
import com.ruoyi.server.entity.vo.AppMapGeoCodeVo;
import com.ruoyi.server.entity.vo.AppMapLocationVo;
import com.ruoyi.common.config.RuoYiConfig;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.RedisUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.GaodeMapProperties;
import com.ruoyi.extend.entity.vo.GaodeIpLocationVo;
import com.ruoyi.extend.enums.ObjectStorageAccessPolicy;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.service.GaodeMapService;
import com.ruoyi.extend.support.AppMapCacheSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * @author Liuwl
 * @since 2026/7/6
 */
@Service("gaodeMapService")
@RequiredArgsConstructor
public class GaodeMapServiceImpl implements GaodeMapService {
    private static final int DEFAULT_DISTANCE_TYPE = 1;
    private static final int STRAIGHT_DISTANCE_TYPE = 0;
    private static final int DRIVING_DISTANCE_TYPE = 1;
    private static final int WALKING_DISTANCE_TYPE = 3;

    /**
     * JSON 解析器。
     */
    private final ObjectMapper objectMapper;

    /**
     * 高德地图配置。
     */
    private final GaodeMapProperties amapProperties;

    /** 用于将地图图片持久化到项目当前配置的对象存储。 */
    private final ObjectStorageService objectStorageService;
    /**
     * {@inheritDoc}
     */

    @Override
    public String convertCoordinates(String location, String coordinateType) {
        validateLocation(location);
        ensureMapServiceEnabled();

        String sourceCoordinateType = StringUtils.trim(coordinateType).toLowerCase(Locale.ROOT);
        if ("gcj02".equals(sourceCoordinateType) || "autonavi".equals(sourceCoordinateType)) {
            return location;
        }
        if (!"gps".equals(sourceCoordinateType)) {
            throw new ServiceException("不支持的坐标系类型");
        }

        HttpRequest request = HttpRequest.newBuilder(buildCoordinateConvertUri(location))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        return parseCoordinateConvertResponse(response.body());
    }

    @Override
    public AppMapLocationVo reverseGeocoding(String location, String coordinateType) {
        validateLocation(location);
        ensureMapServiceEnabled();

        String normalizedCoordinateType = StringUtils.trim(coordinateType).toLowerCase(Locale.ROOT);
        String gaodeLocation = "gps".equals(normalizedCoordinateType)
                ? convertCoordinates(location, "gps")
                : location;
        if (StringUtils.isNotBlank(normalizedCoordinateType)
                && !"gps".equals(normalizedCoordinateType)
                && !"gcj02".equals(normalizedCoordinateType)
                && !"autonavi".equals(normalizedCoordinateType)) {
            throw new ServiceException("不支持的坐标系类型");
        }

        String cacheKey = AppMapCacheSupport.buildReverseGeocodeCacheKey(gaodeLocation, "gcj02");
        AppMapLocationVo cachedLocation = RedisUtils.getCacheObject(cacheKey);
        if (cachedLocation != null) {
            return cachedLocation;
        }

        HttpRequest request = HttpRequest.newBuilder(buildReverseGeocodeUri(gaodeLocation))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        AppMapLocationVo locationVo = parseReverseGeocodeResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, locationVo, Duration.ofSeconds(amapProperties.getCacheSeconds()));
        return locationVo;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AppMapGeoCodeVo geocoding(String address, String city) {
        validateAddress(address);
        ensureMapServiceEnabled();

        String cacheKey = AppMapCacheSupport.buildGeocodeCacheKey(address, city);
        AppMapGeoCodeVo cachedGeoCode = RedisUtils.getCacheObject(cacheKey);
        if (cachedGeoCode != null) {
            return cachedGeoCode;
        }

        HttpRequest request = HttpRequest.newBuilder(buildGeocodeUri(address, city))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        AppMapGeoCodeVo geoCodeVo = parseGeocodeResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, geoCodeVo, Duration.ofSeconds(amapProperties.getCacheSeconds()));
        return geoCodeVo;
    }

    @Override
    public List<AppMapDistanceVo> distance(String origins, String destination, Integer type) {
        int distanceType = resolveDistanceType(type);
        validateDistanceRequest(origins, destination);
        ensureMapServiceEnabled();

        String cacheKey = AppMapCacheSupport.buildDistanceCacheKey(origins, destination, distanceType);
        List<AppMapDistanceVo> cachedResult = RedisUtils.getCacheObject(cacheKey);
        if (cachedResult != null) {
            return cachedResult;
        }

        HttpRequest request = HttpRequest.newBuilder(buildDistanceUri(origins, destination, distanceType))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        List<AppMapDistanceVo> distanceList = parseDistanceResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, distanceList, Duration.ofSeconds(amapProperties.getCacheSeconds()));
        return distanceList;
    }

    @Override
    public GaodeIpLocationVo ipLocation(String ip) {
        ensureMapServiceEnabled();

        String cacheKey = AppMapCacheSupport.buildIpLocationCacheKey(ip);
        GaodeIpLocationVo cachedResult = RedisUtils.getCacheObject(cacheKey);
        if (cachedResult != null) {
            return cachedResult;
        }

        HttpRequest request = HttpRequest.newBuilder(buildIpLocationUri(ip))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        GaodeIpLocationVo ipLocationVo = parseIpLocationResponse(response.body());
        RedisUtils.setCacheObject(cacheKey, ipLocationVo, Duration.ofSeconds(amapProperties.getCacheSeconds()));
        return ipLocationVo;
    }

    @Override
    public String staticMap(String location, Integer zoom, String size,
                            Integer scale, String markers, String labels,
                            String paths, Integer traffic) {

        ensureMapServiceEnabled();
        validateStaticMap(location, zoom, markers, labels, paths);

        String filename = buildStaticMapFilename(location, zoom, size, scale, markers, labels, paths, traffic);
        Path legacyStorageDir = Paths.get(RuoYiConfig.getProfile(), "staticmap");
        Path legacyImagePath = legacyStorageDir.resolve(filename);
        String cacheKey = AppMapCacheSupport.buildStaticMapCacheKey(
                location, zoom, size, scale, markers, labels, paths, traffic);

        // 新缓存只保存对象存储地址。忽略升级前缓存的 /profile 路径，并在命中旧磁盘图片时惰性迁移。
        String cachedUrl = RedisUtils.getCacheObject(cacheKey);
        if (StringUtils.isNotBlank(cachedUrl) && !cachedUrl.startsWith("/profile/staticmap/")) {
            deleteLegacyStaticMapFileQuietly(legacyImagePath);
            return cachedUrl;
        }

        if (Files.exists(legacyImagePath)) {
            try {
                byte[] legacyImage = Files.readAllBytes(legacyImagePath);
                if (isStaticMapImage(legacyImage)) {
                    String uploadedUrl = uploadStaticMapImage(legacyImage, filename);
                    RedisUtils.setCacheObject(cacheKey, uploadedUrl, Duration.ofSeconds(amapProperties.getCacheSeconds()));
                    deleteLegacyStaticMapFileQuietly(legacyImagePath);
                    return uploadedUrl;
                }
                Files.deleteIfExists(legacyImagePath);
            } catch (IOException exception) {
                throw new ServiceException("读取旧静态地图缓存失败");
            }
        }

        // 请求高德下载图片；校验响应，避免将服务商错误报文上传到对象存储。
        HttpRequest request = HttpRequest.newBuilder(buildStaticMapUri(
                        location, zoom, size, scale, markers, labels, paths, traffic))
                .timeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .GET()
                .build();
        HttpResponse<byte[]> response = sendBytes(request);
        byte[] image = response.body();

        if (response.statusCode() < 200 || response.statusCode() >= 300 || !isStaticMapImage(image)) {
            RedisUtils.deleteObject(cacheKey);
            throw new ServiceException(buildStaticMapFailureMessage(response));
        }

        String accessUrl = uploadStaticMapImage(image, filename);
        RedisUtils.setCacheObject(cacheKey, accessUrl, Duration.ofSeconds(amapProperties.getCacheSeconds()));
        return accessUrl;
    }
    /**
     * 发送高德HTTP请求并返回字节数组响应。
     */
    private HttpResponse<byte[]> sendBytes(HttpRequest request) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ServiceException("地图服务请求失败");
        }
    }

    /** 校验高德返回的是可被客户端解码的 PNG/JPEG 图片，避免上传错误报文。 */
    private boolean isStaticMapImage(byte[] image) {
        if (image == null || image.length < 8) {
            return false;
        }
        boolean png = image[0] == (byte) 0x89 && image[1] == 0x50 && image[2] == 0x4E && image[3] == 0x47
                && image[4] == 0x0D && image[5] == 0x0A && image[6] == 0x1A && image[7] == 0x0A;
        boolean jpeg = image[0] == (byte) 0xFF && image[1] == (byte) 0xD8 && image[2] == (byte) 0xFF;
        return png || jpeg;
    }

    /**
     * 将通过签名校验的高德静态地图图片上传到公开对象桶。
     * 对象键保持参数摘要命名，便于复用缓存；扩展名和 Content-Type 依据图片签名决定。
     */
    private String uploadStaticMapImage(byte[] image, String generatedFilename) {
        boolean png = isPngStaticMapImage(image);
        String extension = png ? ".png" : ".jpg";
        int extensionIndex = generatedFilename.lastIndexOf('.');
        String baseName = extensionIndex < 0 ? generatedFilename : generatedFilename.substring(0, extensionIndex);
        String objectKey = "staticmap/" + baseName + extension;
        String contentType = png ? "image/png" : "image/jpeg";
        return objectStorageService.putBytes(image, objectKey, contentType, ObjectStorageAccessPolicy.PUBLIC)
                .getAccessUrl();
    }

    private boolean isPngStaticMapImage(byte[] image) {
        return image != null && image.length >= 8
                && image[0] == (byte) 0x89 && image[1] == 0x50 && image[2] == 0x4E && image[3] == 0x47
                && image[4] == 0x0D && image[5] == 0x0A && image[6] == 0x1A && image[7] == 0x0A;
    }

    private void deleteLegacyStaticMapFileQuietly(Path imagePath) {
        try {
            Files.deleteIfExists(imagePath);
        } catch (IOException ignored) {
            // 对象上传已成功时，本地旧缓存清理失败不应阻断地图图片返回。
        }
    }
    /**
     * 将高德静态地图接口返回的错误码和说明反馈给调用端，便于区分 Key 权限、配额和网络问题。
     * 只读取响应中的 info/infocode，不回显请求 URL 或 Key。
     */
    private String buildStaticMapFailureMessage(HttpResponse<byte[]> response) {
        String info = "";
        String infocode = "";
        byte[] body = response.body();
        if (body != null && body.length > 0) {
            try {
                JsonNode error = objectMapper.readTree(body);
                if (error != null && error.isObject()) {
                    info = error.path("info").asText("");
                    infocode = error.path("infocode").asText("");
                }
            } catch (IOException ignored) {
                // 非 JSON 错误页只报告 HTTP 状态，避免把服务端 HTML 或 URL 返回给 App 用户。
            }
        }

        if (StringUtils.isNotBlank(info) || StringUtils.isNotBlank(infocode)) {
            StringBuilder message = new StringBuilder("高德静态地图接口返回错误");
            if (StringUtils.isNotBlank(info)) {
                message.append("：").append(limitDiagnosticText(info, 120));
            }
            if (StringUtils.isNotBlank(infocode)) {
                message.append("（错误码 ").append(limitDiagnosticText(infocode, 32)).append("）");
            }
            return message.toString();
        }

        return "高德静态地图接口未返回图片（HTTP " + response.statusCode() + "）";
    }

    private String limitDiagnosticText(String value, int maxLength) {
        String text = StringUtils.trim(value);
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }
    private URI buildStaticMapUri(String location, Integer zoom, String size, Integer scale,
                                  String markers, String labels, String paths, Integer traffic) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(amapProperties.getStaticMapUrl())
                .queryParam("key", amapProperties.getKey());
        if (StringUtils.isNotBlank(location)) {
            builder.queryParam("location", StringUtils.trim(location));
        }
        if (zoom != null) {
            builder.queryParam("zoom", zoom);
        }
        if (StringUtils.isNotBlank(size)) {
            builder.queryParam("size", StringUtils.trim(size));
        }
        if (scale != null) {
            builder.queryParam("scale", scale);
        }
        if (StringUtils.isNotBlank(markers)) {
            builder.queryParam("markers", StringUtils.trim(markers));
        }
        if (StringUtils.isNotBlank(labels)) {
            builder.queryParam("labels", StringUtils.trim(labels));
        }
        if (StringUtils.isNotBlank(paths)) {
            builder.queryParam("paths", StringUtils.trim(paths));
        }
        if (traffic != null) {
            builder.queryParam("traffic", traffic);
        }
        return builder.build().encode().toUri();
    }

    /**
     * 计算静态地图文件名（基于参数的MD5哈希）。
     *
     * <p>相同参数生成相同文件名，实现本地去重。</p>
     */
    private String buildStaticMapFilename(String location, Integer zoom, String size, Integer scale,
                                          String markers, String labels, String paths, Integer traffic) {
        String raw = (location != null ? location : "") + "|"
                + (zoom != null ? zoom : "") + "|"
                + (size != null ? size : "") + "|"
                + (scale != null ? scale : "") + "|"
                + (markers != null ? markers : "") + "|"
                + (labels != null ? labels : "") + "|"
                + (paths != null ? paths : "") + "|"
                + (traffic != null ? traffic : "");
        return md5Hex(raw) + ".png";
    }

    /**
     * 计算字符串的MD5十六进制摘要。
     */
    private String md5Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new ServiceException("MD5摘要算法不可用");
        }
    }



    /**
     * 校验静态地图入参。
     */
    private void validateStaticMap(String location, Integer zoom,
                                   String markers, String labels, String paths) {
        if (StringUtils.isBlank(location)
                && StringUtils.isBlank(markers)
                && StringUtils.isBlank(labels)
                && StringUtils.isBlank(paths)) {
            throw new ServiceException("location、markers、labels、paths 至少填写一个");
        }
        if (StringUtils.isBlank(markers)
                && StringUtils.isBlank(labels)
                && StringUtils.isBlank(paths)) {
            if (StringUtils.isBlank(location)) {
                throw new ServiceException("未传 markers/labels/paths 时 location 不能为空");
            }
            if (zoom == null) {
                throw new ServiceException("未传 markers/labels/paths 时 zoom 不能为空");
            }
        }
    }


    /**
     * 解析高德IP定位响应。
     *
     * @param responseBody 响应报文
     * @return IP定位结果
     */
    private GaodeIpLocationVo parseIpLocationResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (!"1".equals(rootNode.path("status").asText())) {
                throw new ServiceException("地图IP定位失败: " + rootNode.path("info").asText("未知错误"));
            }
            GaodeIpLocationVo ipLocationVo = new GaodeIpLocationVo();
            ipLocationVo.setProvince(asText(rootNode, "province"));
            ipLocationVo.setCity(asText(rootNode, "city"));
            ipLocationVo.setAdcode(asText(rootNode, "adcode"));
            ipLocationVo.setRectangle(asText(rootNode, "rectangle"));
            return ipLocationVo;
        } catch (IOException exception) {
            throw new ServiceException("地图IP定位响应解析失败");
        }
    }

    /**
     * 安全读取JSON节点文本。
     *
     * @param rootNode 根节点
     * @param fieldName 字段名
     * @return 字段文本，缺失时返回空字符串
     */
    private String asText(JsonNode rootNode, String fieldName) {
        JsonNode childNode = rootNode.path(fieldName);
        // 这里如果是一个不存在的节点就返回空字符串而不是Null
        if (childNode.isMissingNode() || childNode.isNull()) {
            return "";
        }
        // 这里如果是一个空数组也会返回一个空字符串而不是一个空数组
        if (childNode.isArray() && childNode.isEmpty()) {
            return "";
        }
        // 这里调用内部的asText方法 如果节点不存在或者为空，则返回空字符串而不是返回默认的null
        // 这里的参数就是指定默认值
        return childNode.asText("");
    }

    /**
     * 构建高德IP定位请求地址。
     *
     * @param ip IP地址，可为空
     * @return 请求地址
     */
    private URI buildIpLocationUri(String ip) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(amapProperties.getIpLocationUrl())
                .queryParam("key", amapProperties.getKey());
        if (StringUtils.isNotBlank(ip)) {
            builder.queryParam("ip", StringUtils.trim(ip));
        }
        // 注意：这里用 build() 不用 build(true)，因为IP本身是纯ASCII，但保持一致性
        return builder.build().toUri();
    }

    /**
     * 确认地图服务已经正确启用。
     */
    private void ensureMapServiceEnabled() {
        if (!amapProperties.isEnabled()) {
            throw new ServiceException("地图服务未启用");
        }
        if (StringUtils.isBlank(amapProperties.getKey())) {
            throw new ServiceException("地图服务 Key 未配置");
        }
    }

    /**
     * 校验经纬度字符串格式。
     *
     * @param location 经纬度字符串
     */
    private void validateLocation(String location) {
        if (StringUtils.isBlank(location)) {
            throw new ServiceException("location 不能为空");
        }
        String[] coordinateValues = location.split(",");
        if (coordinateValues.length != 2
                || StringUtils.isBlank(coordinateValues[0])
                || StringUtils.isBlank(coordinateValues[1])) {
            throw new ServiceException("location 格式不正确，应为“经度,纬度”");
        }
    }

    /**
     * 校验地理编码入参。
     *
     * @param address 地址全文
     */
    private void validateAddress(String address) {
        if (StringUtils.isBlank(address)) {
            throw new ServiceException("address 不能为空");
        }
    }

    /**
     * 构建高德逆地理请求地址。
     *
     * @param location 经纬度
     * @return 请求地址
     */
    private URI buildReverseGeocodeUri(String location) {
        return UriComponentsBuilder.fromHttpUrl(amapProperties.getReverseGeocodeUrl())
                .queryParam("key", amapProperties.getKey())
                .queryParam("location", location)
                .queryParam("extensions", "base")
                .build()
                .toUri();
    }

    /**
     * 构建高德 GPS 坐标转换请求地址。
     *
     * @param location GPS 经纬度
     * @return 坐标转换请求地址
     */
    private URI buildCoordinateConvertUri(String location) {
        return UriComponentsBuilder.fromHttpUrl(amapProperties.getCoordinateConvertUrl())
                .queryParam("key", amapProperties.getKey())
                .queryParam("locations", location)
                .queryParam("coordsys", "gps")
                .build()
                .toUri();
    }

    /**
     * 构建高德地理编码请求地址。
     *
     * @param address 地址全文
     * @param city 城市名称、城市电话区号或行政区 adcode
     * @return 请求地址
     */
    private URI buildGeocodeUri(String address, String city) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(amapProperties.getGeocodeUrl())
                .queryParam("key", amapProperties.getKey())
                .queryParam("address", StringUtils.trim(address));
        if (StringUtils.isNotBlank(city)) {
            builder.queryParam("city", StringUtils.trim(city));
        }
        return builder.build().toUri();
    }

    /**
     * 构建高德距离测量请求地址。
     *
     * <p>高德距离测量接口要求 origins 与 destination 使用高德坐标系下的“经度,纬度”字符串；
     * origins 可以一次传多个起点，多个起点用英文竖线分隔，返回结果通过 origin_id 对应原始顺序。</p>
     *
     * @param origins 起点坐标，多个坐标用英文竖线分隔
     * @param destination 终点坐标
     * @param type 距离类型，0 直线距离、1 驾车距离、3 步行距离
     * @return 请求地址
     */
    private URI buildDistanceUri(String origins, String destination, int type) {
        return UriComponentsBuilder.fromHttpUrl(amapProperties.getDistanceUrl())
                .queryParam("key", amapProperties.getKey())
                .queryParam("origins", StringUtils.trim(origins))
                .queryParam("destination", StringUtils.trim(destination))
                .queryParam("type", type)
                .build()
                .toUri();
    }

    /**
     * 发送高德 HTTP 请求。
     *
     * @param request HTTP 请求
     * @return HTTP 响应
     */
    private HttpResponse<String> send(HttpRequest request) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(amapProperties.getTimeoutMs()))
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new ServiceException("地图服务请求失败");
        }
    }

    /**
     * 解析高德逆地理响应。
     *
     * @param responseBody 响应报文
     * @return 地址信息
     */
    /**
     * 解析高德坐标转换响应。
     *
     * @param responseBody 高德返回的 JSON 报文
     * @return 高德 GCJ-02 坐标
     */
    private String parseCoordinateConvertResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (!"1".equals(rootNode.path("status").asText())) {
                throw new ServiceException("地图坐标转换失败: " + rootNode.path("info").asText("未知错误"));
            }

            String convertedLocations = rootNode.path("locations").asText("");
            String convertedLocation = convertedLocations.split(";")[0].trim();
            validateLocation(convertedLocation);
            return convertedLocation;
        } catch (IOException exception) {
            throw new ServiceException("地图坐标转换响应解析失败");
        }
    }
    private AppMapLocationVo parseReverseGeocodeResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (!"1".equals(rootNode.path("status").asText())) {
                throw new ServiceException("地图服务返回失败: " + rootNode.path("info").asText("未知错误"));
            }
            JsonNode addressComponentNode = rootNode.path("regeocode").path("addressComponent");
            AppMapLocationVo locationVo = new AppMapLocationVo();
            locationVo.setCityCode(addressComponentNode.path("citycode").asText(""));
            locationVo.setAdcode(addressComponentNode.path("adcode").asText(""));
            locationVo.setProvince(addressComponentNode.path("province").asText(""));
            String cityName = resolveCityName(addressComponentNode.path("city"));
            locationVo.setCity(StringUtils.isNotBlank(cityName) ? cityName : locationVo.getProvince());
            locationVo.setDistrict(addressComponentNode.path("district").asText(""));
            locationVo.setTownship(addressComponentNode.path("township").asText(""));
            JsonNode streetNumberNode = addressComponentNode.path("streetNumber");
            locationVo.setStreet(streetNumberNode.path("street").asText(""));
            locationVo.setNumber(streetNumberNode.path("number").asText(""));
            locationVo.setFullAddress(rootNode.path("regeocode").path("formatted_address").asText(""));
            return locationVo;
        } catch (IOException exception) {
            throw new ServiceException("地图服务响应解析失败");
        }
    }

    /**
     * 解析高德地理编码响应。
     *
     * @param responseBody 响应报文
     * @return 经纬度信息
     */
    private AppMapGeoCodeVo parseGeocodeResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (!"1".equals(rootNode.path("status").asText())) {
                throw new ServiceException("地图服务返回失败: " + rootNode.path("info").asText("未知错误"));
            }
            JsonNode geocodeNode = rootNode.path("geocodes");
            if (!geocodeNode.isArray() || geocodeNode.isEmpty()) {
                throw new ServiceException("未查询到匹配的地址坐标");
            }

            JsonNode firstGeocodeNode = geocodeNode.get(0);
            String location = firstGeocodeNode.path("location").asText("");
            String[] coordinateValues = location.split(",");
            if (coordinateValues.length != 2) {
                throw new ServiceException("地图服务返回的坐标格式不正确");
            }

            AppMapGeoCodeVo geoCodeVo = new AppMapGeoCodeVo();
            geoCodeVo.setLongitude(StringUtils.trim(coordinateValues[0]));
            geoCodeVo.setLatitude(StringUtils.trim(coordinateValues[1]));
            geoCodeVo.setLocation(location);
            geoCodeVo.setAdcode(firstGeocodeNode.path("adcode").asText(""));
            geoCodeVo.setCityCode(firstGeocodeNode.path("citycode").asText(""));
            geoCodeVo.setProvince(firstGeocodeNode.path("province").asText(""));
            geoCodeVo.setCity(resolveCityName(firstGeocodeNode.path("city")));
            geoCodeVo.setDistrict(firstGeocodeNode.path("district").asText(""));
            geoCodeVo.setFullAddress(firstGeocodeNode.path("formatted_address").asText(""));
            return geoCodeVo;
        } catch (IOException exception) {
            throw new ServiceException("地图服务响应解析失败");
        }
    }

    /**
     * 解析高德距离测量响应。
     *
     * <p>高德返回的 distance 是米，duration 是秒。这里保留原始字符串字段，避免前端或后续业务需要
     * 对齐高德结果时丢失原始值；同时额外换算公里数，方便列表排序、附近门店筛选等业务直接使用。</p>
     *
     * @param responseBody 响应报文
     * @return 测距结果列表
     */
    private List<AppMapDistanceVo> parseDistanceResponse(String responseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(responseBody);
            if (!"1".equals(rootNode.path("status").asText())) {
                throw new ServiceException("地图距离测量失败: " + rootNode.path("info").asText("未知错误"));
            }
            JsonNode resultsNode = rootNode.path("results");
            if (!resultsNode.isArray() || resultsNode.isEmpty()) {
                throw new ServiceException("地图距离测量未返回结果");
            }

            List<AppMapDistanceVo> distanceList = new ArrayList<>();
            for (JsonNode resultNode : resultsNode) {
                AppMapDistanceVo distanceVo = new AppMapDistanceVo();
                distanceVo.setOriginId(resultNode.path("origin_id").asText(""));
                distanceVo.setDestinationId(resolveDestinationId(resultNode));
                distanceVo.setDistanceMeters(resultNode.path("distance").asText(""));
                distanceVo.setDistanceKilometers(parseDistanceKilometers(distanceVo.getDistanceMeters()));
                distanceVo.setDurationSeconds(resultNode.path("duration").asText(""));
                distanceVo.setInfo(resultNode.path("info").asText(""));
                distanceVo.setCode(resultNode.path("code").asText(""));
                distanceList.add(distanceVo);
            }
            return distanceList;
        } catch (IOException exception) {
            throw new ServiceException("地图距离测量响应解析失败");
        }
    }

    /**
     * 解析高德返回的终点序号。
     *
     * <p>高德距离测量历史响应字段常见为 dest_id。这里兼容 destination_id，是为了避免上游字段名
     * 细微调整时导致客户端完全拿不到终点序号。</p>
     */
    private String resolveDestinationId(JsonNode resultNode) {
        String destinationId = resultNode.path("dest_id").asText("");
        if (StringUtils.isNotBlank(destinationId)) {
            return destinationId;
        }
        return resultNode.path("destination_id").asText("");
    }

    /**
     * 将米转换为公里，保留三位小数。
     *
     * <p>高德失败或异常场景下 distance 可能不是标准数字，返回 null 可以让调用方仍然拿到原始
     * distanceMeters 做排查，不因为派生字段换算失败而丢弃整条测距结果。</p>
     */
    private BigDecimal parseDistanceKilometers(String distanceMeters) {
        if (StringUtils.isBlank(distanceMeters)) {
            return null;
        }
        try {
            return new BigDecimal(StringUtils.trim(distanceMeters))
                    .divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * 提取高德返回的城市名称。
     *
     * <p>直辖市场景下 city 可能是数组，这里优先回退到省名称，避免前端拿不到城市文案。</p>
     *
     * @param cityNode 城市节点
     * @return 城市名称
     */
    private String resolveCityName(JsonNode cityNode) {
        if (cityNode == null || cityNode.isMissingNode() || cityNode.isNull()) {
            return "";
        }
        if (cityNode.isTextual()) {
            return cityNode.asText("");
        }
        if (cityNode.isArray() && cityNode.isEmpty()) {
            return "";
        }
        if (cityNode.isArray() && cityNode.size() > 0) {
            return cityNode.get(0).asText("");
        }
        return cityNode.asText("");
    }

    /**
     * 解析并校验距离测量类型。
     */
    private int resolveDistanceType(Integer type) {
        int distanceType = type == null ? DEFAULT_DISTANCE_TYPE : type;
        if (distanceType != STRAIGHT_DISTANCE_TYPE
                && distanceType != DRIVING_DISTANCE_TYPE
                && distanceType != WALKING_DISTANCE_TYPE) {
            throw new ServiceException("type 仅支持 0（直线距离）、1（驾车距离）、3（步行距离）");
        }
        return distanceType;
    }

    /**
     * 校验距离测量入参。
     *
     * <p>origins 支持多个起点，因此不能直接复用单点坐标校验；这里先拆分起点列表，再逐个使用
     * validateLocation 校验单个坐标，确保传给高德前已经满足“经度,纬度”的基本格式。</p>
     */
    private void validateDistanceRequest(String origins, String destination) {
        if (StringUtils.isBlank(origins)) {
            throw new ServiceException("origins 不能为空");
        }
        String[] originValues = origins.split("\\|");
        for (String origin : originValues) {
            validateLocation(StringUtils.trim(origin));
        }
        validateLocation(destination);
    }
}
