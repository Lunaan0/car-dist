package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import com.ruoyi.common.utils.StringUtils;

import java.text.SimpleDateFormat;
import java.util.Date;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

/**
 * App 端个人身份展示规则。
 *
 * <p>该类是纯计算逻辑，供接口和单元测试共用。资料查询以数据库是否已保存姓名和身份证号为准，
 * 暂不重复校验姓名内容、身份证格式或校验位，以兼容已有历史资料；身份证第 17 位（下标 16）
 * 为数字时，奇数显示先生、偶数显示女士。</p>
 */
public final class AppIdentityProfileSupport {

    public static final String UNBOUND_MASKED_NAME = "李**";
    private static final int[] ID_CARD_WEIGHTS = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
    private static final char[] ID_CARD_CHECK_CODES = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    private AppIdentityProfileSupport() {
    }

    /**
     * 兼容只需要基础身份资料的旧调用方；组织名称缺失时保持原有空值语义。
     */
    public static AppUserProfileVO buildProfile(DistUser user) {
        return buildProfile(user, null, null);
    }

    public static AppUserProfileVO buildProfile(DistUser user, String storeName, String parentName) {
        boolean identityBound = isIdentityBound(user.getRealName(), user.getIdCardNo());
        String maskedName = identityBound ? maskName(user.getRealName()) : UNBOUND_MASKED_NAME;
        return AppUserProfileVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .avatar(user.getAvatar())
            .roleType(user.getRoleType() != null ? user.getRoleType().getCode() : null)
            .storeEmployee(user.getIsStoreEmployee())
            .promotionCode(user.getPromotionCode())
            .level(user.getLevel() != null ? user.getLevel().getCode() : null)
            .registeredAt(formatRegisteredAt(user.getCreateTime()))
            .storeName(storeName)
            .companyId(user.getCompanyId())
            .companyName(user.getCompanyName())
            .companyType(user.getCompanyType())
            .provinceName(user.getProvinceName())
            .cityName(user.getCityName())
            .districtName(user.getDistrictName())
            .parentName(parentName)
            // 脱敏展示字段
            .displayName(identityBound ? maskedName + resolveTitle(user.getIdCardNo()) : UNBOUND_MASKED_NAME)
            .realName(maskedName)
            .identityBound(identityBound)
            .maskedIdCardNo(identityBound ? maskIdCardNo(user.getIdCardNo()) : "")
            .phone(maskPhone(user.getPhone()))
            .maskedEmail(maskEmail(user.getEmail()))
            .build();
    }

    public static boolean isIdentityBound(String realName, String idCardNo) {
        // 已保存的历史资料可能未经过当前接口的身份证校验位规则，查询时不能将其错误降级为未绑定。
        return isNotBlank(realName) && isNotBlank(idCardNo);
    }

    public static boolean isValidIdCardNo(String idCardNo) {
        if (idCardNo == null || !idCardNo.matches("^[1-9]\\d{16}[0-9Xx]$")) {
            return false;
        }
        int weightedSum = 0;
        for (int index = 0; index < ID_CARD_WEIGHTS.length; index++) {
            weightedSum += Character.digit(idCardNo.charAt(index), 10) * ID_CARD_WEIGHTS[index];
        }
        return ID_CARD_CHECK_CODES[weightedSum % ID_CARD_CHECK_CODES.length]
            == Character.toUpperCase(idCardNo.charAt(17));
    }

    public static String resolveTitle(String idCardNo) {
        if (idCardNo == null || idCardNo.length() <= 16 || !Character.isDigit(idCardNo.charAt(16))) {
            return "";
        }
        int genderSequence = Character.digit(idCardNo.charAt(16), 10);
        return genderSequence % 2 == 0 ? "女士" : "先生";
    }

    /** 姓名仅保留首字符，供所有 App 接口复用同一脱敏口径。 */
    public static String maskName(String realName) {
        String normalizedName = realName.trim();
        if (normalizedName.length() <= 1) {
            return normalizedName + "**";
        }
        return normalizedName.substring(0, 1) + "**";
    }

    /** 身份证号保留前六位和后四位，中间统一隐藏。 */
    public static String maskIdCardNo(String idCardNo) {
        // 非标准长度的历史值仍需可查询，但不能按 18 位规则截取，以免接口因脏数据抛出下标异常。
        if (idCardNo.length() < 15) {
            return "***";
        }
        return idCardNo.substring(0, 6) + "********" + idCardNo.substring(14).toUpperCase();
    }

    /**
     * 解析 App 服务订单联系人。客户端未填写时优先使用实名，其次使用账号名称。
     */
    public static String resolveContactName(DistUser user, String explicitName) {
        if (isNotBlank(explicitName)) {
            return explicitName.trim();
        }
        if (user != null && isNotBlank(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (user != null && isNotBlank(user.getUsername())) {
            return user.getUsername().trim();
        }
        return null;
    }

    /**
     * 解析 App 服务订单联系电话。客户端未填写时使用当前用户手机号。
     */
    public static String resolveContactPhone(DistUser user, String explicitPhone) {
        if (isNotBlank(explicitPhone)) {
            return explicitPhone.trim();
        }
        if (user != null && isNotBlank(user.getPhone())) {
            return user.getPhone().trim();
        }
        return null;
    }

    /** 手机号保留前三位和后四位。 */
    public static String maskPhone(String phone) {
        return StringUtils.hide(phone, 3, 7);
    }

    /** 邮箱仅保留本地部分首字符和完整域名。 */
    public static String maskEmail(String email) {
        if (StringUtils.isEmpty(email)) {
            return "";
        }
        String normalizedEmail = email.trim();
        int atIndex = normalizedEmail.indexOf('@');
        if (atIndex <= 0 || atIndex == normalizedEmail.length() - 1) {
            return "***";
        }
        return normalizedEmail.substring(0, 1) + "***" + normalizedEmail.substring(atIndex);
    }

    private static String formatRegisteredAt(Date createTime) {
        return createTime == null ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(createTime);
    }
}
