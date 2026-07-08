package com.ruoyi.test;

import com.ruoyi.extend.config.AliyunSmsProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * @author Liuwl
 * @since 2026/7/8
 */
@SpringBootTest
public class TestAliyunProperties {

    @Autowired
    private AliyunSmsProperties aliyunSmsProperties;

    @Test
    public void test() {
        System.out.println(aliyunSmsProperties.getAccessKeyId());
        System.out.println(aliyunSmsProperties.getAccessKeySecret());
    }
}
