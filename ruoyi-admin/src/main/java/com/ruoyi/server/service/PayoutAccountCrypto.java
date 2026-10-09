package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.MoneyGatewayProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/** 密文绑定账户归属和字段用途，阻止跨用户/环境复制；所有环境均需显式配置密钥。 */
@Component
@RequiredArgsConstructor
public class PayoutAccountCrypto {
    private final MoneyGatewayProperties properties;
    private final SecureRandom random = new SecureRandom();

    public String encrypt(String value, String context) {
        try {
            String keyId = properties.getAccountEncryptionKeyId();
            byte[] key = key(keyId);
            if (value == null || value.isBlank() || context == null || context.isBlank()) throw new IllegalArgumentException();
            byte[] nonce = new byte[12]; random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] envelope = Arrays.copyOf(nonce, nonce.length + encrypted.length);
            System.arraycopy(encrypted, 0, envelope, nonce.length, encrypted.length);
            return "v1:" + keyId + ":" + Base64.getEncoder().encodeToString(envelope);
        } catch (Exception error) {
            // 不保留可能包含输入值的异常原因，也不使用任何内置测试密钥。
            throw new ServiceException("提现账户加密配置不可用");
        }
    }

    public String decrypt(String value, String context) {
        try {
            String[] parts = value.split(":", 3);
            if (parts.length != 3 || !"v1".equals(parts[0]) || context == null || context.isBlank()) throw new IllegalArgumentException();
            byte[] envelope = Base64.getDecoder().decode(parts[2]);
            if (envelope.length < 29) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(parts[1]), "AES"),
                new GCMParameterSpec(128, Arrays.copyOf(envelope, 12)));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(envelope, 12, envelope.length - 12), StandardCharsets.UTF_8);
        } catch (Exception error) {
            throw new ServiceException("提现账户无法读取，请联系管理员核查密钥版本");
        }
    }

    private byte[] key(String id) {
        if (id == null || !id.matches("[a-zA-Z0-9_-]{1,40}")) throw new IllegalArgumentException();
        byte[] key = Base64.getDecoder().decode(properties.getAccountEncryptionKeys().get(id));
        if (key.length != 32) throw new IllegalArgumentException();
        return key;
    }
}
