package com.ruoyi.extend.service.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class WeChatServiceTest {

    @Test
    void shouldEncodeCode2SessionQueryParameters() {
        String url = WeChatService.buildCode2SessionUrl("wx-app+id", "secret/with=reserved", "code+with/slash=sign");

        assertTrue(url.contains("appid=wx-app%2Bid"));
        assertTrue(url.contains("secret=secret%2Fwith%3Dreserved"));
        assertTrue(url.contains("js_code=code%2Bwith%2Fslash%3Dsign"));
    }
}
