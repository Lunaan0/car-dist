package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.config.WeChatProperties;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeChatService {

    private static final String CODE2SESSION_URL =
            "https://api.weixin.qq.com/sns/jscode2session?appid=%s&secret=%s&js_code=%s&grant_type=authorization_code";

    private final WeChatProperties weChatProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 用小程序code换取openid和session_key
     */
    public WeChatSession code2session(String code) {
        String url = String.format(CODE2SESSION_URL,
                weChatProperties.getAppId(), weChatProperties.getAppSecret(), code);

        HttpClient client = HttpClient.newHttpClient();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode node = objectMapper.readTree(response.body());

            if (node.has("errcode") && node.get("errcode").asInt() != 0) {
                log.error("微信code2session失败: {}", response.body());
                throw new ServiceException("微信登录失败: " + node.get("errmsg").asText());
            }

            WeChatSession session = new WeChatSession();
            session.setOpenid(node.get("openid").asText());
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
            log.error("微信code2session异常", e);
            throw new ServiceException("微信登录请求失败");
        }
    }

    @lombok.Data
    public static class WeChatSession {
        private String openid;
        private String sessionKey;
        private String unionid;
    }
}