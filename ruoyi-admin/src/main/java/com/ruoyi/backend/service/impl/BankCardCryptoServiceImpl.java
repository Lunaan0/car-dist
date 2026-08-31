package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.service.BankCardCryptoService;
import com.ruoyi.common.exception.ServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * 银行卡号 AES-GCM 加解密实现。
 *
 * <p>加密密钥通过 {@code app.finance.bank-card-encryption-key} 配置，必须是 32 字节（AES-256）的 Base64 编码值。
 * 若未配置（开发环境常见），Bean 仍可正常初始化，但实际加解密调用会直接抛出 ServiceException 提示密钥未配置。</p>
 */
@Service
public class BankCardCryptoServiceImpl implements BankCardCryptoService {

    private static final Logger log = LoggerFactory.getLogger(BankCardCryptoServiceImpl.class);
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final int AES_256_KEY_BYTES = 32;
    /**
     * 本项目当前仅模拟提现流程，未接入真实支付或清结算渠道时用于保证演示数据可重复读取的固定密钥。
     * 该值不具备生产环境的密钥强度和轮换能力，生产环境必须关闭模拟模式并通过环境变量提供独立密钥。
     */
    private static final String MOCK_KEY_BASE64 = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    /** 密钥未配置时返回的提示消息 */
    private static final String KEY_NOT_CONFIGURED_MSG = "银行卡加密密钥未配置，请在 app.finance.bank-card-encryption-key 中设置 32 字节 Base64 密钥";

    private final byte[] key;

    /**
     * 从配置读取 Base64 密钥。
     *
     * @param keyBase64 配置项 {@code app.finance.bank-card-encryption-key}，允许为空（开发环境常见），
     *                  但实际加解密调用前必须配置好有效密钥。
     */
    @Autowired
    public BankCardCryptoServiceImpl(@Value("${app.finance.bank-card-encryption-key:}") String keyBase64,
                                     @Value("${app.finance.bank-card-encryption-mock-enabled:false}") boolean mockEnabled,
                                     Environment environment) {
        if (mockEnabled && isProductionProfile(environment)) {
            throw new ServiceException("生产环境禁止启用银行卡加密模拟模式");
        }
        if (keyBase64 == null || keyBase64.isBlank()) {
            if (mockEnabled) {
                log.warn("未配置银行卡加密密钥，当前仅按模拟提现流程使用内置演示密钥；生产环境必须关闭模拟模式并配置独立密钥");
                key = Base64.getDecoder().decode(MOCK_KEY_BASE64);
                return;
            }
            log.warn("app.finance.bank-card-encryption-key 未配置，银行卡加解密功能暂不可用");
            key = null;
            return;
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(keyBase64);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException("银行卡加密密钥配置格式错误：必须是有效的 Base64 字符串");
        }
        if (decoded.length != AES_256_KEY_BYTES) {
            throw new ServiceException(
                "银行卡加密密钥必须是 " + AES_256_KEY_BYTES + " 字节 Base64 值，当前长度=" + decoded.length);
        }
        key = decoded;
    }

    /** 保留测试和少量内部调用使用的双参数构造器，默认按非生产环境处理。 */
    public BankCardCryptoServiceImpl(String keyBase64, boolean mockEnabled) {
        this(keyBase64, mockEnabled, new StandardEnvironment());
    }

    private boolean isProductionProfile(Environment environment) {
        if (environment == null) return false;
        for (String profile : environment.getActiveProfiles()) {
            String normalized = profile == null ? "" : profile.trim().toLowerCase(java.util.Locale.ROOT);
            if ("prod".equals(normalized) || "production".equals(normalized)
                || normalized.startsWith("prod-") || normalized.startsWith("prod_")
                || normalized.startsWith("prod.") || normalized.startsWith("production-")
                || normalized.startsWith("production_") || normalized.startsWith("production.")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String encrypt(String plainText) {
        ensureKeyConfigured();
        try {
            byte[] iv = new byte[IV_LENGTH];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return "v1:" + Base64.getEncoder().encodeToString(payload);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException("银行卡号加密失败");
        }
    }

    @Override
    public String decrypt(String cipherText) {
        ensureKeyConfigured();
        try {
            if (cipherText == null || !cipherText.startsWith("v1:")) {
                throw new ServiceException("银行卡密文格式错误");
            }
            byte[] payload = Base64.getDecoder().decode(cipherText.substring(3));
            byte[] iv = Arrays.copyOfRange(payload, 0, IV_LENGTH);
            byte[] encrypted = Arrays.copyOfRange(payload, IV_LENGTH, payload.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException("银行卡号解密失败");
        }
    }

    /** 调用加解密前确认密钥已配置。 */
    private void ensureKeyConfigured() {
        if (key == null) {
            throw new ServiceException(KEY_NOT_CONFIGURED_MSG);
        }
    }
}
