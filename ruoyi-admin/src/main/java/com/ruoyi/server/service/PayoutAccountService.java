package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.config.AppAuthSmsCodeProperties;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.domain.DistPayoutAccount;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AlipayPayoutAccountBindDTO;
import com.ruoyi.server.entity.vo.PayoutAccountVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistPayoutAccountMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

/** 四端共享本人收款账户；可提现资格与额度仍由各业务服务决定。 */
@Service
@RequiredArgsConstructor
public class PayoutAccountService {
    private final DistPayoutAccountMapper accounts;
    private final DistUserMapper users;
    private final IAppAuthService auth;
    private final AppAuthSmsCodeProperties sms;
    private final MoneyGatewayProperties properties;
    private final PayoutAccountCrypto crypto;

    public PayoutAccountVO currentAlipay(Long userId) {
        requireUser(userId, false);
        DistPayoutAccount account = findAlipay(userId);
        return account == null ? null : view(account);
    }

    public void sendBindingCode(Long userId) {
        DistUser user = requireUser(userId, false);
        requireSecureSms();
        auth.sendSensitiveOperationSmsCode(user.getPhone());
    }

    @Transactional(rollbackFor = Exception.class)
    public PayoutAccountVO bindAlipay(Long userId, AlipayPayoutAccountBindDTO dto) {
        // 锁用户行串行化首次绑定/换绑，与唯一索引共同防止并发覆盖版本。
        DistUser user = requireUser(userId, true);
        requireSecureSms();
        String accountValue = clean(dto == null ? null : dto.getAccount(), 128);
        String name = clean(dto == null ? null : dto.getRealName(), 80);
        String code = clean(dto == null ? null : dto.getSmsCode(), 12);
        if (accountValue.length() < 3 || accountValue.chars().anyMatch(Character::isWhitespace)) {
            throw new ServiceException("支付宝账号格式不正确");
        }
        if (!name.equals(user.getRealName().trim())) throw new ServiceException("收款人姓名必须与本人实名信息一致");
        auth.verifySensitiveOperationSmsCode(user.getPhone(), code);
        DistPayoutAccount account = findAlipay(userId);
        LocalDateTime now = LocalDateTime.now();
        if (account == null) {
            account = new DistPayoutAccount();
            account.setUserId(userId); account.setProvider("ALIPAY"); account.setAccountEnvironment(environment());
            account.setRevision(1L); account.setCreateTime(now);
        } else {
            account.setRevision(Math.addExact(account.getRevision(), 1L));
        }
        account.setAccountCiphertext(crypto.encrypt(accountValue, context(account, "account")));
        account.setRealNameCiphertext(crypto.encrypt(name, context(account, "name")));
        account.setUpdateTime(now);
        int changed = account.getId() == null ? accounts.insert(account) : accounts.updateById(account);
        if (changed != 1) throw new ServiceException("收款账户保存失败，请重新提交");
        return view(account);
    }

    /** 申请创建时调用并复制全部字段到出款快照，后续打款不得重新读取当前绑定账户。 */
    public AccountSnapshot snapshotAlipay(Long userId, Long accountId) {
        DistUser user = requireUser(userId, false);
        DistPayoutAccount account = accountId == null ? null : accounts.selectById(accountId);
        if (account == null || !Objects.equals(account.getUserId(), userId) || !"ALIPAY".equals(account.getProvider())
            || !environment().equals(account.getAccountEnvironment())) {
            throw new ServiceException("提现收款账户不存在或不属于当前用户及环境");
        }
        if (!user.getRealName().trim().equals(crypto.decrypt(account.getRealNameCiphertext(), context(account, "name")))) {
            throw new ServiceException("实名信息已变化，请重新绑定收款账户");
        }
        return new AccountSnapshot(account.getId(), userId, account.getProvider(), account.getAccountEnvironment(),
            account.getRevision(), account.getAccountCiphertext(), account.getRealNameCiphertext());
    }

    private DistPayoutAccount findAlipay(Long userId) {
        return accounts.selectOne(new LambdaQueryWrapper<DistPayoutAccount>().eq(DistPayoutAccount::getUserId, userId)
            .eq(DistPayoutAccount::getProvider, "ALIPAY").eq(DistPayoutAccount::getAccountEnvironment, environment()));
    }

    private DistUser requireUser(Long id, boolean lock) {
        if (id == null || id <= 0) throw new ServiceException("请先登录");
        DistUser user = lock ? users.selectOne(new LambdaQueryWrapper<DistUser>().eq(DistUser::getId, id).last("FOR UPDATE"))
            : users.selectById(id);
        if (user == null || Boolean.TRUE.equals(user.getStatus()) || user.getRoleType() == null
            || user.getRoleType() == DistUserRoleType.ADMIN) throw new ServiceException("当前账户不可管理提现收款账户");
        if (user.getRealName() == null || user.getRealName().isBlank()) throw new ServiceException("请先完善本人实名信息");
        if (user.getPhone() == null || user.getPhone().isBlank()) throw new ServiceException("请先绑定手机号");
        return user;
    }

    private void requireSecureSms() {
        if (properties.getDeployment() == MoneyGatewayProperties.Deployment.PRODUCTION
            && (Boolean.TRUE.equals(sms.getTestModeEnabled()) || !Boolean.TRUE.equals(sms.getEnabled()))) {
            throw new ServiceException("生产提现账户操作必须启用真实短信验证");
        }
    }

    private String environment() {
        return properties.getDeployment() == MoneyGatewayProperties.Deployment.PRODUCTION ? "production" : "test";
    }

    private PayoutAccountVO view(DistPayoutAccount account) {
        String value = crypto.decrypt(account.getAccountCiphertext(), context(account, "account"));
        String name = crypto.decrypt(account.getRealNameCiphertext(), context(account, "name"));
        return new PayoutAccountVO(account.getId(), account.getProvider(), account.getAccountEnvironment(), account.getRevision(),
            mask(value), name.substring(0, 1) + "**", account.getUpdateTime());
    }

    private static String mask(String value) {
        return value.length() <= 4 ? "****" : value.substring(0, 2) + "****" + value.substring(value.length() - 2);
    }

    private String clean(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max || value.chars().anyMatch(Character::isISOControl)) {
            throw new ServiceException("收款账户信息不完整或格式不正确");
        }
        return value.trim();
    }

    private static String context(DistPayoutAccount account, String field) {
        return context(account.getUserId(), account.getProvider(), account.getAccountEnvironment(), account.getRevision(), field);
    }

    public static String context(Long userId, String provider, String environment, Long revision, String field) {
        return "payout-account|" + userId + "|" + provider + "|" + environment + "|" + revision + "|" + field;
    }

    public record AccountSnapshot(Long accountId, Long userId, String provider, String environment, Long revision,
                                  @com.fasterxml.jackson.annotation.JsonIgnore String accountCiphertext,
                                  @com.fasterxml.jackson.annotation.JsonIgnore String realNameCiphertext) {
        @Override public String toString() { return "AccountSnapshot[accountId=" + accountId + ", revision=" + revision + "]"; }
    }
}
