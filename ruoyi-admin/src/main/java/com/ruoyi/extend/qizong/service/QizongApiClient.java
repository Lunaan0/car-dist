package com.ruoyi.extend.qizong.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.extend.qizong.config.QizongProperties;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.qizong.exception.QizongApiTransportException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** 企宗开放平台公共请求封装。所有业务接口必须通过本类发起，避免重复实现签名算法。 */
@Component
@Slf4j
public class QizongApiClient {
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 只对不会创建新合同的查询/链接接口做很少次数的传输层重试。 */
    private static final Set<String> RETRYABLE_APIS = Set.of(
        "organizationIdentityInfo", "ChannelDescribeOrganizationSeals", "DescribeTemplates",
        "CreateSignUrls", "ChannelCreateFlowSignUrl", "DescribeFlowDetailInfo", "DescribeResourceUrlsByFlows");
    private static final int QUERY_MAX_ATTEMPTS = 2;

    private final QizongProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Clock clock;

    /** Spring 运行时使用的构造器；四参数构造器保留给测试注入可控的 HTTP 客户端和时钟。 */
    @Autowired
    public QizongApiClient(QizongProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper,
            HttpClient.newBuilder().connectTimeout(java.time.Duration.ofMillis(properties.getConnectTimeoutMs())).build(),
            Clock.system(java.time.ZoneId.of(properties.getTimeZone())));
    }

    public QizongApiClient(QizongProperties properties, ObjectMapper objectMapper,
                           HttpClient httpClient, Clock clock) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.clock = clock;
    }

    /**
     * 调用企宗接口并返回完整响应 JSON。调用方只能依赖 code=0 的响应 data，
     * 不能把供应商的错误码当作本地签署成功。
     */
    public JsonNode call(String apiName, Map<String, ?> payload) {
        if (!properties.isEnabled()) {
            throw new ServiceException("企宗电子签未启用");
        }
        if (apiName == null || apiName.isBlank()) {
            throw new ServiceException("企宗接口名称不能为空");
        }
        if (properties.getAppKey() == null || properties.getAppKey().isBlank()
            || properties.getAppSecret() == null || properties.getAppSecret().isBlank()) {
            throw new ServiceException("企宗电子签 app_key 或 app_secret 未配置");
        }
        int maxAttempts = RETRYABLE_APIS.contains(apiName.trim()) ? QUERY_MAX_ATTEMPTS : 1;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return callOnce(apiName, payload);
            } catch (QizongApiTransportException exception) {
                if (attempt >= maxAttempts) {
                    throw exception;
                }
                try {
                    Thread.sleep(80L * attempt);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                    throw new QizongApiTransportException("企宗接口重试被中断：" + apiName,
                        interruptedException);
                }
                log.debug("企宗查询接口传输失败，准备有限重试：name={}, attempt={}/{}",
                    apiName, attempt, maxAttempts);
            }
        }
        throw new ServiceException("企宗接口调用失败：" + apiName);
    }

    private JsonNode callOnce(String apiName, Map<String, ?> payload) {
        try {
            String dataJson = objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
            String encodedData = URLEncoder.encode(dataJson, StandardCharsets.UTF_8);
            TreeMap<String, String> parameters = new TreeMap<>();
            parameters.put("app_key", properties.getAppKey().trim());
            parameters.put("data", encodedData);
            parameters.put("format", valueOrDefault(properties.getFormat(), "json"));
            parameters.put("name", apiName.trim());
            parameters.put("timestamp", LocalDateTime.now(clock).format(TIMESTAMP_FORMAT));
            // PDF 规范中的 version 示例为空；保留部署传入的版本值，但不能把显式空值改写成猜测的版本号。
            parameters.put("version", properties.getVersion() == null ? "" : properties.getVersion().trim());

            String sign = sign(parameters, properties.getAppSecret());
            Map<String, String> requestBody = new java.util.LinkedHashMap<>(parameters);
            requestBody.put("sign", sign);
            String body = objectMapper.writeValueAsString(requestBody);
            int timeoutMs = properties.getTimeout() > 0 ? properties.getTimeout() : properties.getReadTimeoutMs();
            HttpRequest request = HttpRequest.newBuilder(resolveEndpoint())
                .timeout(java.time.Duration.ofMillis(Math.max(1_000, timeoutMs)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
            HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 429 || response.statusCode() >= 500) {
                throw new QizongApiTransportException("企宗接口 HTTP 状态异常：" + response.statusCode());
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ServiceException("企宗接口 HTTP 状态异常：" + response.statusCode());
            }
            if (response.body() == null || response.body().isBlank()) {
                throw new ServiceException("企宗接口返回空响应：" + apiName);
            }
            JsonNode root = objectMapper.readTree(response.body());
            if (root == null || !root.isObject()) {
                throw new ServiceException("企宗接口返回非 JSON 对象：" + apiName);
            }
            String code = root.path("code").asText();
            if (!"0".equals(code)) {
                String message = firstText(root.path("message").asText(null), root.path("msg").asText(null),
                    root.path("sub_msg").asText(null), "未知错误");
                throw new ServiceException("企宗接口 " + apiName + " 失败（" + code + "）:" + message);
            }
            log.debug("企宗接口调用成功：name={}, httpStatus={}", apiName, response.statusCode());
            return root;
        } catch (ServiceException exception) {
            throw exception;
        } catch (QizongApiTransportException exception) {
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new QizongApiTransportException("企宗接口调用被中断：" + apiName, exception);
        } catch (java.io.IOException exception) {
            throw new QizongApiTransportException("企宗接口传输失败：" + apiName, exception);
        } catch (Exception exception) {
            throw new ServiceException("企宗接口调用失败：" + apiName + "，" + exception.getMessage());
        }
    }

    public JsonNode data(JsonNode response) {
        if (response == null) return com.fasterxml.jackson.databind.node.NullNode.getInstance();
        JsonNode data = response.get("data");
        if (data == null || data.isNull()) return response;
        // 部分开放平台网关会把业务 data 二次序列化为 JSON 字符串。企宗不同部署若出现
        // 这种响应，统一在公共客户端解包，避免每个 Provider 接口分别猜测响应形态。
        // 普通文本不得被当作成功业务数据，防止上游异常页或提示语绕过结��校验。
        if (data.isTextual()) {
            String value = data.asText();
            if (value == null || value.isBlank()) {
                return com.fasterxml.jackson.databind.node.NullNode.getInstance();
            }
            try {
                JsonNode decoded = objectMapper.readTree(value);
                if (decoded == null || (!decoded.isObject() && !decoded.isArray())) {
                    throw new ServiceException("企宗接口 data 不是有效 JSON 对象或数组");
                }
                return decoded;
            } catch (ServiceException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new ServiceException("企宗接口 data JSON 解析失败");
            }
        }
        return data;
    }

    public static String sign(Map<String, String> parameters, String secret) {
        String joined = parameters.entrySet().stream()
            .filter(entry -> entry.getValue() != null)
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + entry.getValue())
            .collect(Collectors.joining());
        String source = secret + joined + secret;
        try {
            byte[] digest = MessageDigest.getInstance("MD5")
                .digest(source.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest).toUpperCase(java.util.Locale.ROOT);
        } catch (Exception exception) {
            throw new ServiceException("无法计算企宗接口签名");
        }
    }

    private URI resolveEndpoint() {
        String endpoint = properties.getEndpoint() == null ? "" : properties.getEndpoint().trim();
        if (endpoint.isBlank()) throw new ServiceException("企宗 API Endpoint 未配置");
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new ServiceException("企宗 API Endpoint 格式无效");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
            || uri.getHost().isBlank() || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new ServiceException("企宗 API Endpoint 必须使用不含用户信息的 HTTPS 地址");
        }
        return uri;
    }

    private String valueOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String firstText(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value.trim();
        }
        return null;
    }
}
