package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 独立测试库中的模拟提现卡配置。所有字段默认关闭/留空，生产环境没有任何默认卡数据。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.finance.test-withdrawal-card")
public class TestWithdrawalCardProperties {
    private Boolean enabled = false;
    /** 显式确认当前数据源是隔离测试库，防止测试开关被误带入生产。 */
    private Boolean isolatedTestDatabase = false;
    private String targetUsername;
    private String bankName;
    private String cardNumber;
}
