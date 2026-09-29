package com.ruoyi.server.utils;

import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserLevel;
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

    /** 组织树中的区域代理优先显示其负责区域；其它账号仍显示真实姓名或账号。 */
    public static String organizationTreeLabel(DistUser user) {
        if (user == null) {
            return null;
        }
        String regionName = user.getLevel() == null ? null : switch (user.getLevel()) {
            case PROVINCE_AGENT -> user.getProvinceName();
            case CITY_AGENT -> user.getCityName();
            case DISTRICT_AGENT -> user.getDistrictName();
            default -> null;
        };
        if (StringUtils.isEmpty(regionName)) {
            return optionLabel(user);
        }
        String levelText = user.getLevel() == null ? "未知层级" : levelText(user.getLevel().getCode());
        return regionName.trim() + " / " + levelText + " / " + user.getPhone();
    }
}
