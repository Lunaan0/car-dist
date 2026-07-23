package com.ruoyi.backend.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 保持强制下线逻辑与 Redis 的单用户 token 索引契约一致。
 */
public class AppTokenServiceForceLogoutContractTest {

    public static void main(String[] args) throws Exception {
        Path sourcePath = Path.of("src/main/java/com/ruoyi/backend/service/AppTokenService.java");
        String source = Files.readString(sourcePath, StandardCharsets.UTF_8);

        require(source.contains("public boolean forceLogout(Long distUserId)"), "缺少按用户 ID 强制下线的方法");
        require(source.contains("String activeToken = getActiveUserToken(distUserId);"), "强制下线必须使用用户 token 索引");
        require(source.contains("removeToken(activeToken);"), "强制下线必须复用 token 删除逻辑");
    }

    private static void require(boolean expression, String message) {
        if (!expression) {
            throw new AssertionError(message);
        }
    }
}
