package com.ruoyi.extend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeChatService {

    private static final String CODE2SESSION_URL =
            "https://api.weixin.qq.com/sns/jscode2session?appid=%s&secret=%s&js_code=%s&grant_type=authorization_code";

    private static final String MOBILE_OAUTH_URL =
            "https://api.weixin.qq.com/sns/oauth2/access_token?appid=%s&secret=%s&code=%s&grant_type=authorization_code";
    private static final String MOBILE_USERINFO_URL =
            "https://api.weixin.qq.com/sns/userinfo?access_token=%s&openid=%s&lang=zh_CN";
    private final WeChatProperties weChatProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();


    // WeChatService.java 新增方法,这里是增加消息订阅的逻辑
    private static final String ACCESS_TOKEN_CACHE_KEY = "wechat:access_token";
    private static final String STABLE_TOKEN_URL =
            "https://api.weixin.qq.com/cgi-bin/stable_token";
    private static final String SUBSCRIBE_SEND_URL =
            "https://api.weixin.qq.com/cgi-bin/message/subscribe/send?access_token=%s";

    private final StringRedisTemplate stringRedisTemplate;  // 新增依赖注入

    /**
     * 获取 access_token（优先从 Redis 取，不存在则调微信接口）
     */
    public String getAccessToken() {
        // 1. 从 Redis 获取
        String cached = stringRedisTemplate.opsForValue().get(ACCESS_TOKEN_CACHE_KEY);
        if (StringUtils.isNotEmpty(cached)) {
            return cached;
        }

        // 2. 调微信接口获取
        try {
            String body = String.format(
                    "{\"grant_type\":\"client_credential\",\"appid\":\"%s\",\"secret\":\"%s\",\"force_refresh\":false}",
                    weChatProperties.getAppId(), weChatProperties.getAppSecret()
            );

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(STABLE_TOKEN_URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());

            if (node.has("errcode")) {
                log.error("获取access_token失败: {}", response.body());
                throw new ServiceException("获取微信access_token失败");
            }

            String accessToken = node.get("access_token").asText();
            int expiresIn = node.get("expires_in").asInt();

            // 3. 缓存到 Redis，设置过期时间（提前 200s 过期，安全余量）
            stringRedisTemplate.opsForValue().set(
                    ACCESS_TOKEN_CACHE_KEY, accessToken,
                    Math.max(expiresIn - 200, 60), TimeUnit.SECONDS
            );

            log.info("成功获取并缓存 access_token");
            return accessToken;

        } catch (Exception e) {
            log.error("获取access_token异常", e);
            throw new ServiceException("获取微信access_token失败");
        }
    }

    /**
     * 发送订阅消息
     * @param openid      用户 openid
     * @param templateId  模板 ID
     * @param page        点击消息跳转的小程序页面
     * @param data        模板数据（key 为模板字段名，value 为展示内容）
     */
    public boolean sendSubscribeMessage(String openid, String templateId,
                                        String page, Map<String, String> data) {
        if (weChatProperties.isMockSubscribeMode()) {
            log.info("Mock WeChat subscription delivery: openid={}, templateId={}, page={}, data={}", openid, templateId, page, data);
            // 开发环境只记录本次应发送的内容，不申请 token、不访问微信，便于验证通知触发、模板参数和日志留痕。
            log.info("微信订阅消息模拟发送成功: openid={}, templateId={}, page={}, data={}", openid, templateId, page, data);
            return true;
        }
        try {
            weChatProperties.validateSubscribeConfiguration();
            String accessToken = getAccessToken();
            String url = String.format(SUBSCRIBE_SEND_URL, accessToken);

            Map<String, Map<String, String>> templateData = new LinkedHashMap<>();
            data.forEach((key, value) -> templateData.put(key, Map.of("value", StringUtils.defaultString(value))));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("touser", openid);
            payload.put("template_id", templateId);
            payload.put("page", StringUtils.defaultString(page, ""));
            payload.put("data", templateData);
            payload.put("miniprogram_state", weChatProperties.getResolvedMiniprogramState());
            String body = objectMapper.writeValueAsString(payload);

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());

            int errCode = node.get("errcode").asInt();
            if (errCode == 0) {
                log.info("订阅消息发送成功, openid={}, templateId={}", openid, templateId);
                return true;
            }

            // 常见错误码处理
            String errMsg = node.path("errmsg").asText();
            log.error("订阅消息发送失败, openid={}, errcode={}, errmsg={}", openid, errCode, errMsg);

            // 43101: 用户拒绝接受消息（无需重试）
            // 40003: openid 无效
            // 40037: template_id 不正确
            return false;

        } catch (Exception e) {
            log.error("发送订阅消息异常, openid={}", openid, e);
            return false;
        }
    }


    /**
     * 用小程序 code 换取 openid 和 session_key。
     */
    public WeChatSession code2session(String code) {
        String url = buildCode2SessionUrl(weChatProperties.getAppId(), weChatProperties.getAppSecret(), code);

        HttpClient client = HttpClient.newHttpClient();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());

            if (node.has("errcode") && node.get("errcode").asInt() != 0) {
                int errCode = node.get("errcode").asInt();
                String errMsg = node.path("errmsg").asText();
                log.error("微信 code2session 失败, appId={}, errCode={}, response={}",
                        weChatProperties.getAppId(), errCode, response.body());
                throw new ServiceException(buildWechatLoginError(errCode, errMsg));
            }

            WeChatSession session = new WeChatSession();
            session.setOpenid(node.path("openid").asText());
            if (node.has("session_key")) {
                session.setSessionKey(node.get("session_key").asText());
            }
            if (node.has("unionid")) {
                session.setUnionid(node.get("unionid").asText());
            }
            return session;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("微信 code2session 异常", e);
            throw new ServiceException("微信登录请求失败");
        }
    }

    public String getLoginMode() {
        return weChatProperties.getResolvedLoginMode();
    }

    /** 用微信开放平台移动应用的临时 code 换取身份标识；access_token 不落库也不返回客户端。 */
    public WeChatSession mobileAppCode2session(String code) {
        String appId = weChatProperties.getMobileApp().getAppId();
        String appSecret = weChatProperties.getMobileApp().getAppSecret();
        if (StringUtils.isEmpty(appId) || StringUtils.isEmpty(appSecret)) {
            throw new ServiceException("未配置移动 App 微信登录凭据");
        }
        String url = String.format(MOBILE_OAUTH_URL, encodeQueryParameter(appId), encodeQueryParameter(appSecret), encodeQueryParameter(code));
        try {
            HttpResponse<String> response = HttpClient.newHttpClient().send(HttpRequest.newBuilder().uri(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());
            if (node.has("errcode") && node.path("errcode").asInt() != 0) {
                throw new ServiceException("移动 App 微信登录失败: " + node.path("errmsg").asText());
            }
            String openid = node.path("openid").asText();
            if (StringUtils.isEmpty(openid)) throw new ServiceException("移动 App 微信登录未返回 openid");
            WeChatSession session = new WeChatSession();
            session.setOpenid(openid);
            session.setUnionid(node.path("unionid").asText(null));
            String scope = node.path("scope").asText("");
            if (scope.contains("snsapi_userinfo")) {
                loadMobileUserInfo(session, node.path("access_token").asText(null));
            }
            return session;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("移动 App 微信登录请求失败", e);
            throw new ServiceException("移动 App 微信登录请求失败");
        }
    }

    /**
     * 仅在 OAuth scope 明确包含 snsapi_userinfo 时使用 access_token 请求资料。
     * token 只存在当前方法栈，不进入 Redis、数据库或日志；资料接口失败时保留基础登录结果。
     */
    private void loadMobileUserInfo(WeChatSession session, String accessToken) {
        if (session == null || StringUtils.isEmpty(accessToken)) {
            return;
        }
        try {
            String url = String.format(MOBILE_USERINFO_URL,
                    encodeQueryParameter(accessToken), encodeQueryParameter(session.getOpenid()));
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder().uri(URI.create(url)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());
            if (node.has("errcode") && node.path("errcode").asInt() != 0) {
                log.warn("微信资料授权失败，errCode={}, errmsg={}", node.path("errcode").asInt(), node.path("errmsg").asText(""));
                return;
            }
            String returnedOpenid = node.path("openid").asText("");
            if (!session.getOpenid().equals(returnedOpenid)) {
                log.warn("微信资料授权返回 openid 不一致，已忽略资料");
                return;
            }
            session.setWechatNickname(node.path("nickname").asText(null));
            session.setWechatAvatarUrl(node.path("headimgurl").asText(null));
            session.setProfileAuthorized(true);
        } catch (Exception exception) {
            log.warn("微信资料授权请求失败，已降级为无微信资料登录，reason={}", exception.getMessage());
        }
    }


    /**
     * 微信登录 code 是短时且只能使用一次的凭据，其中可能包含加号、斜杠等 URL 保留字符。
     * 必须按查询参数编码后再发送，否则微信会收到被篡改的 code 并返回 invalid code。
     */
    static String buildCode2SessionUrl(String appId, String appSecret, String code) {
        return String.format(
            CODE2SESSION_URL,
            encodeQueryParameter(appId),
            encodeQueryParameter(appSecret),
            encodeQueryParameter(code)
        );
    }

    private static String encodeQueryParameter(String value) {
        return URLEncoder.encode(StringUtils.defaultString(value), StandardCharsets.UTF_8);
    }

    private String buildWechatLoginError(int errCode, String errMsg) {
        if (errCode == 40029) {
            return "微信登录失败: " + errMsg
                    + "。请优先检查当前运行的小程序 AppID 是否与后端 wechat.app-id 一致，"
                    + "并确认使用的是微信小程序的 AppID/AppSecret，而不是公众号测试号；"
                    + "同时注意 code 只能使用一次且有效期很短。";
        }

        if (errCode == 40125) {
            return "微信登录失败: " + errMsg
                    + "。后端配置的 AppSecret 无效，请检查 wechat.app-secret。";
        }

        return "微信登录失败: " + errMsg;
    }

    @lombok.Data
    public static class WeChatSession {
        private String openid;
        private String sessionKey;
        private String unionid;
        private String wechatNickname;
        private String wechatAvatarUrl;
        private boolean profileAuthorized;
    }
}
