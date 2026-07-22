package com.ruoyi.backend.service;

/** 银行卡号加解密服务；密钥仅从部署环境注入。 */
public interface BankCardCryptoService {
    String encrypt(String plainText);
    String decrypt(String cipherText);
}
