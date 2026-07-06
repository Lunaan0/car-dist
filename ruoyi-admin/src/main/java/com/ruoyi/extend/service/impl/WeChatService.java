package com.ruoyi.extend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.extend.config.WeChatProperties;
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
     * 用小程序 code 换取 openid 和 session_key。
     */
    public WeChatSession code2session(String code) {
        String url = String.format(
                CODE2SESSION_URL,
                weChatProperties.getAppId(),
                weChatProperties.getAppSecret(),
                code
        );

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
    }
}
