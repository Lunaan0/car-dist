package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import com.ruoyi.common.utils.StringUtils;

/**
 * App 端个人身份展示规则。
 *
 * <p>该类是纯计算逻辑，供接口和单元测试共用：只有姓名与合法的 18 位身份证同时存在
 * 才视为已绑定。身份证第 17 位（下标 16）奇数为男性、偶数为女性。</p>
 */
public final class AppIdentityProfileSupport {

    public static final String UNBOUND_MASKED_NAME = "李**";
    private static final int[] ID_CARD_WEIGHTS = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
    private static final char[] ID_CARD_CHECK_CODES = {'1', '0', 'X', '9', '8', '7', '6', '5', '4', '3', '2'};

    private AppIdentityProfileSupport() {
    }

    public static AppUserProfileVO buildProfile(DistUser user) {
        boolean identityBound = isIdentityBound(user.getRealName(), user.getIdCardNo());
        String maskedName = identityBound ? maskName(user.getRealName()) : UNBOUND_MASKED_NAME;
        return AppUserProfileVO.builder()
            .displayName(identityBound ? user.getRealName() + resolveTitle(user.getIdCardNo()) : UNBOUND_MASKED_NAME)
            .maskedName(maskedName)
            .identityBound(identityBound)
            .maskedIdCardNo(identityBound ? maskIdCardNo(user.getIdCardNo()) : "")
            .phone(StringUtils.hide(user.getPhone(), 3, 7))
            .avatar(user.getAvatar())
            .username(user.getUsername())
            .build();
    }

    public static boolean isIdentityBound(String realName, String idCardNo) {
        return StringUtils.isNotEmpty(realName) && isValidIdCardNo(idCardNo);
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
        if (!isValidIdCardNo(idCardNo)) {
            return "";
        }
        int genderSequence = Character.digit(idCardNo.charAt(16), 10);
        return genderSequence % 2 == 0 ? "女士" : "先生";
    }

    private static String maskName(String realName) {
        String normalizedName = realName.trim();
        if (normalizedName.length() <= 1) {
            return normalizedName + "**";
        }
        return normalizedName.substring(0, 1) + "**";
    }

    private static String maskIdCardNo(String idCardNo) {
        return idCardNo.substring(0, 6) + "********" + idCardNo.substring(14).toUpperCase();
    }
}
