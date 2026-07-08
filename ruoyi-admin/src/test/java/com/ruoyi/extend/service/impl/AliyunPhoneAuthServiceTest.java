package com.ruoyi.extend.service.impl;

import com.ruoyi.extend.config.AliyunPhoneAuthProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AliyunPhoneAuthServiceTest {

    @Test
    void shouldResolveMobileFromMockTokenWhenMockEnabled() {
        AliyunPhoneAuthProperties properties = new AliyunPhoneAuthProperties();
        properties.setMockEnabled(true);
        AliyunPhoneAuthService service = new AliyunPhoneAuthService(properties);

        assertEquals("13800138000", service.getMobileByToken("mock:13800138000"));
    }
}
