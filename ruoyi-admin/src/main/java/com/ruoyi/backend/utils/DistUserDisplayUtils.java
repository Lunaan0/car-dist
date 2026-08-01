package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.common.utils.StringUtils;

/** 分销成员名称、层级和选项标签的统一展示口径。 */
public final class DistUserDisplayUtils {

    private DistUserDisplayUtils() {
    }

    public static String displayName(DistUser user) {
        if (user == null) {
            return null;
        }
        if (StringUtils.isNotEmpty(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername().trim();
        }
        return user.getId() == null ? null : "ID:" + user.getId();
    }

    public static String displayNameOrDefault(DistUser user, String defaultValue) {
        String displayName = displayName(user);
        return StringUtils.isNotEmpty(displayName) ? displayName : defaultValue;
    }

    public static String displayNameOrDash(DistUser user) {
        return displayNameOrDefault(user, "-");
    }

    public static String levelText(Integer level) {
        String message = EnumUtils.getMessageByCode(DistUserLevel.class, level);
        return message == null ? "未知" : message;
    }

    public static String optionLabel(DistUser user) {
        String levelText = user.getLevel() == null ? "未知层级" : levelText(user.getLevel().getCode());
        return displayNameOrDefault(user, "未命名成员") + " / " + levelText + " / " + user.getPhone();
    }
}
