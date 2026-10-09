package com.ruoyi.server.service;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.config.WeChatProperties;
import com.ruoyi.server.config.MoneyGatewayProperties;
import com.ruoyi.server.entity.vo.PayoutAccountVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentMethod;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.provider.money.MoneyChannelRouter;
import com.ruoyi.server.provider.money.MoneyConfigurationRegistry.Purpose;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 只描述当前用户的渠道/账户准备情况；余额、来源与审核仍在申请及打款事务内校验。 */
@Service
@RequiredArgsConstructor
public class MoneyPayoutCapabilityService {
    private final MoneyChannelRouter router;
    private final MoneyGatewayProperties properties;
    private final DistUserMapper users;
    private final PayoutAccountService accounts;
    private final WeChatProperties wechat;

    public List<Capability> view(Long userId) {
        var user = userId == null ? null : users.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getStatus()) || user.getRoleType() == null
            || user.getRoleType() == DistUserRoleType.ADMIN) throw new ServiceException("当前账户不可申请提现");
        List<Capability> result = new ArrayList<>();
        result.add(new Capability("bank_transfer", true, null, "财务审核后人工打款", null, false));
        for (PaymentMethod method : List.of(PaymentMethod.ALIPAY, PaymentMethod.WECHAT)) {
            String channel = method.getCode() + "_transfer";
            try {
                if (!properties.isEnabled()) throw new ServiceException("在线提现暂未开放");
                var selection = router.select(method, Purpose.PAYOUT);
                if (selection.mode() == MoneyGatewayProperties.Mode.MOCK && (!properties.isMockAllowed()
                    || !properties.isMockPayoutEnabled() || properties.getDeployment() == MoneyGatewayProperties.Deployment.PRODUCTION)) {
                    throw new ServiceException("模拟出款尚未开放");
                }
                if (user.getRealName() == null || user.getRealName().isBlank()
                    || user.getPhone() == null || user.getPhone().isBlank()) throw new ServiceException("请先完善实名信息和手机号");
                if (method == PaymentMethod.ALIPAY) {
                    PayoutAccountVO account = accounts.currentAlipay(userId);
                    result.add(new Capability(channel, true, selection.environment(), selection.mode() == MoneyGatewayProperties.Mode.MOCK
                        ? "模拟出款，仅测试，不会真实到账" : null, account, account == null));
                } else {
                    String appId = wechat.getMobileApp() == null ? null : wechat.getMobileApp().getAppId();
                    if (appId == null || appId.isBlank() || !Objects.equals(appId, selection.appId())
                        || user.getWechatAppOpenid() == null || user.getWechatAppOpenid().isBlank()) {
                        throw new ServiceException("请绑定当前 App 的微信收款身份");
                    }
                    result.add(new Capability(channel, true, selection.environment(), selection.mode() == MoneyGatewayProperties.Mode.MOCK
                        ? "模拟确认由测试后台推进，不会真实到账" : "打款后需在微信确认收款", null, false));
                }
            } catch (ServiceException unavailable) {
                // 配置错误可能包含内部信息，返回统一渠道提示，不将密钥路径暴露给 App。
                result.add(new Capability(channel, false, null, "渠道或收款身份尚未就绪", null, false));
            }
        }
        return result;
    }

    public record Capability(String payoutChannel, boolean available, String environment, String reason,
                             PayoutAccountVO account, boolean requiresAccountBinding) { }
}
