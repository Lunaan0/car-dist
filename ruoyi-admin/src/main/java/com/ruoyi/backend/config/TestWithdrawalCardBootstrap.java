package com.ruoyi.backend.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserBankCard;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistUserBankCardMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.BankCardCryptoService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 仅为独立测试库指定的区域代理预置模拟提现卡。
 *
 * <p>此类不会走普通绑卡的短信消费流程，但同时要求短信测试模式、独立测试库确认和显式卡配置；
 * 任一条件不满足都会拒绝启动，避免生产环境出现默认银行卡或实名校验绕过。</p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.finance.test-withdrawal-card", name = "enabled", havingValue = "true")
public class TestWithdrawalCardBootstrap implements ApplicationRunner {

    private static final String STATUS_ENABLED = "enabled";
    private static final Set<DistUserRoleType> REGIONAL_AGENT_ROLES = Set.of(
        DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT, DistUserRoleType.DISTRICT_AGENT);

    private final TestWithdrawalCardProperties properties;
    private final AppAuthSmsCodeProperties smsCodeProperties;
    private final DistUserMapper userMapper;
    private final DistUserBankCardMapper bankCardMapper;
    private final BankCardCryptoService bankCardCryptoService;

    @Override
    public void run(ApplicationArguments args) {
        // 不在日志中输出用户名、开户人或卡号，避免测试数据意外进入日志系统。
        if (!Boolean.TRUE.equals(smsCodeProperties.getTestModeEnabled())) {
            throw new IllegalStateException("测试银行卡只能在短信测试模式下启用");
        }
        if (!Boolean.TRUE.equals(properties.getIsolatedTestDatabase())) {
            throw new IllegalStateException("测试银行卡只能在已确认的独立测试数据库中启用");
        }
        String username = trim(properties.getTargetUsername());
        String bankName = trim(properties.getBankName());
        String cardNumber = trim(properties.getCardNumber());
        if (username == null || bankName == null || cardNumber == null) {
            throw new IllegalStateException("测试银行卡启用时必须配置目标账号和模拟银行卡数据");
        }
        // 约定 9999 前缀为本系统的合成测试卡，拒绝误写入任何真实银行卡号。
        if (!cardNumber.matches("^9999\\d{12,15}$")) {
            throw new IllegalStateException("测试银行卡必须使用 9999 开头的合成卡号");
        }
        DistUser user = userMapper.selectOne(new LambdaQueryWrapper<DistUser>()
            .eq(DistUser::getUsername, username).last("LIMIT 1"), false);
        if (user == null || Boolean.TRUE.equals(user.getStatus()) || !REGIONAL_AGENT_ROLES.contains(user.getRoleType())) {
            throw new IllegalStateException("测试银行卡目标账号必须是启用的省、市、区县代理");
        }
        if (trim(user.getRealName()) == null) {
            throw new IllegalStateException("测试银行卡目标账号必须先完成实名认证");
        }
        DistUserBankCard enabledCard = bankCardMapper.selectOne(new LambdaQueryWrapper<DistUserBankCard>()
            .eq(DistUserBankCard::getUserId, user.getId())
            .eq(DistUserBankCard::getStatus, STATUS_ENABLED).last("LIMIT 1"), false);
        // 已经有有效卡时不覆盖人工绑卡；这同样满足“打开即可提现”，并避免测试人员的手工换卡被重置。
        if (enabledCard != null) {
            return;
        }
        DistUserBankCard card = bankCardMapper.selectOne(new LambdaQueryWrapper<DistUserBankCard>()
            .eq(DistUserBankCard::getUserId, user.getId()).last("LIMIT 1"), false);
        if (card == null) {
            card = new DistUserBankCard();
            card.setUserId(user.getId());
        }
        card.setCardHolder(user.getRealName().trim());
        card.setBankName(bankName);
        // 卡号只传给既有 AES-GCM 加密服务；本类不保留明文，也不写日志。
        card.setBankCardCiphertext(bankCardCryptoService.encrypt(cardNumber));
        card.setStatus(STATUS_ENABLED);
        card.setCreateBy("test-withdrawal-card-bootstrap");
        card.setUpdateBy("test-withdrawal-card-bootstrap");
        if (card.getId() == null) {
            bankCardMapper.insert(card);
        } else {
            bankCardMapper.updateById(card);
        }
    }

    private String trim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
