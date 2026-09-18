package com.ruoyi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 合同创建时使用的默认电子签提供方。
 *
 * <p>该值只在创建合同记录时读取并冻结到 providerCode，切换配置不会重写任何历史合同，
 * 因而可安全地由本地模拟逐步切换到企宗电子签。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "contract.sign")
public class ContractSignProperties implements EnvironmentAware {
    /**
     * 生产安全默认值必须指向企宗；本地模拟只能通过 CONTRACT_SIGN_DEFAULT_PROVIDER
     * 显式选择，并且仍受模拟开关和生产 Profile 双重保护。
     */
    private String defaultProvider = "qizong";
    /** 管理员企宗电子签测试合同入口的显式开关，生产环境和未开启时均拒绝创建。 */
    private boolean testElectronicSignEnabled;
    /** 生产环境绝不允许新建本地模拟合同，避免测试文件被误作为正式合同。 */
    private boolean productionProfile;

    @Override
    public void setEnvironment(Environment environment) {
        for (String profile : environment.getActiveProfiles()) {
            String normalized = profile == null ? "" : profile.trim().toLowerCase(java.util.Locale.ROOT);
            if ("prod".equals(normalized) || "production".equals(normalized)
                || normalized.startsWith("prod-") || normalized.startsWith("prod_")
                || normalized.startsWith("prod.") || normalized.startsWith("production-")
                || normalized.startsWith("production_") || normalized.startsWith("production.")) {
                productionProfile = true;
                return;
            }
        }
    }
}
