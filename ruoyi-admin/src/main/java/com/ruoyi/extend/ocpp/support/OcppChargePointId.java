package com.ruoyi.extend.ocpp.support;

import com.ruoyi.common.utils.StringUtils;

import java.util.regex.Pattern;

/**
 * OCPP 路径中的 chargePointId 校验规则。
 *
 * <p>只接受可安全放入 URL 路径、日志和凭据配置键的设备标识；设备展示名称仍应使用业务表的 pileName。</p>
 */
public final class OcppChargePointId {

    private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$");

    private OcppChargePointId() {
    }

    public static boolean isValid(String chargePointId) {
        return StringUtils.isNotBlank(chargePointId) && PATTERN.matcher(chargePointId).matches();
    }
}
