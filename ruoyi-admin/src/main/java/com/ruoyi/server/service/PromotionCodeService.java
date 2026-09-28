package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;

/** 推广码的唯一生成、车主资格激活和资格撤销入口。 */
@Service
@RequiredArgsConstructor
public class PromotionCodeService {

    private static final String CODE_PREFIX = "LC";
    private static final String CODE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int CODE_LENGTH = 6;
    private static final int MAX_ATTEMPTS = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final DistUserMapper userMapper;

    /** 供非车主账号创建流程使用；返回尚未被占用的候选码，最终仍由数据库唯一键兜底。 */
    public String generateAvailableCode() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = randomCode();
            if (userMapper.selectCount(new QueryWrapper<DistUser>()
                    .eq("promotion_code", code)) == 0L) {
                return code;
            }
        }
        throw new ServiceException("生成推广码失败，请重试");
    }

    /** 5000元定金到账后幂等给车主分配推广码。 */
    public String assignOwnerCodeIfMissing(Long userId) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            DistUser user = userMapper.selectById(userId);
            if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(user)) {
                throw new ServiceException("仅车主可通过购车定金激活品牌分销推广码");
            }
            if (hasText(user.getPromotionCode())) return user.getPromotionCode();

            String candidate = generateAvailableCode();
            try {
                int updated = userMapper.update(null, new UpdateWrapper<DistUser>()
                    .eq("id", userId)
                    // 历史数据可能以空字符串表达“未分配”；与 NULL 一并纳入同一个原子条件。
                    .and(wrapper -> wrapper.isNull("promotion_code").or().eq("promotion_code", ""))
                    .set("promotion_code", candidate));
                if (updated == 1) return candidate;
            } catch (DuplicateKeyException ignored) {
                // 极小概率并发碰撞，重新生成候选码。
            }
        }
        throw new ServiceException("激活车主推广码失败，请稍后重试");
    }

    /** 区域代理推广码从账号创建后长期有效；条件更新保证历史补码与并发首次访问幂等。 */
    public String assignAgentCodeIfMissing(Long userId) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            DistUser user = userMapper.selectById(userId);
            if (!isAgent(user)) {
                throw new ServiceException("当前账号不是区域代理，无法生成代理推广码");
            }
            if (hasText(user.getPromotionCode())) return user.getPromotionCode();

            String candidate = generateAvailableCode();
            try {
                int updated = userMapper.update(null, new UpdateWrapper<DistUser>()
                    .eq("id", userId)
                    .and(wrapper -> wrapper.isNull("promotion_code").or().eq("promotion_code", ""))
                    .set("promotion_code", candidate));
                if (updated == 1) return candidate;
            } catch (DuplicateKeyException ignored) {
                // 多节点并发或极小概率的候选码冲突时，重新读取或生成，不能向客户端返回未落库的码。
            }
        }
        DistUser refreshed = userMapper.selectById(userId);
        if (isAgent(refreshed) && hasText(refreshed.getPromotionCode())) return refreshed.getPromotionCode();
        throw new ServiceException("生成代理推广码失败，请稍后重试");
    }

    private boolean isAgent(DistUser user) {
        if (user == null || user.getRoleType() == null) return false;
        return user.getRoleType() == DistUserRoleType.DISTRICT_AGENT
            || user.getRoleType() == DistUserRoleType.CITY_AGENT
            || user.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
    }

    /** 无其他有效定金订单时撤销车主推广码；历史订单仍使用已冻结的推荐快照。 */
    public void revokeOwnerCode(Long userId) {
        userMapper.update(null, new UpdateWrapper<DistUser>()
            .eq("id", userId)
            .and(wrapper -> wrapper.eq("role_type", DistUserRoleType.OWNER.getCode())
                .or().eq("owner_wechat_enabled", 1))
            .isNotNull("promotion_code")
            .set("promotion_code", null));
    }

    private String randomCode() {
        StringBuilder code = new StringBuilder(CODE_PREFIX);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return code.toString();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
