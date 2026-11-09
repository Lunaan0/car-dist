package com.ruoyi.server.utils;

import com.ruoyi.common.exception.ServiceException;

/**
 * App 注册手机号区号支持。
 *
 * <p>内地号码保持 11 位裸号存储（历史数据不变）；港澳台号码存储“区号+号码”全格式数字串
 * （如 85261234567、886912345678），与内地 1 开头的 11 位号天然不冲突，
 * dist_user.phone 唯一索引语义不变。</p>
 *
 * <p>港澳台号码当前无法通过国内短信通道验证归属，注册流程由调用方决定跳过短信并进入人工审核；
 * 本类只负责区号解析与格式规范化。</p>
 */
public final class AppPhoneRegionSupport {

    public static final String REGION_CN = "86";
    public static final String REGION_HK = "852";
    public static final String REGION_MO = "853";
    public static final String REGION_TW = "886";

    private AppPhoneRegionSupport() {
    }

    /**
     * 解析客户端传入的区号；支持带/不带 + 号。空值视为内地 86。
     */
    public static String parseRegion(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return REGION_CN;
        }
        String value = raw.trim();
        if (value.startsWith("+")) {
            value = value.substring(1);
        }
        switch (value) {
            case REGION_CN:
            case REGION_HK:
            case REGION_MO:
            case REGION_TW:
                return value;
            default:
                throw new ServiceException("暂不支持该手机号区号");
        }
    }

    public static boolean isMainland(String region) {
        return REGION_CN.equals(region);
    }

    /**
     * 校验并规范化手机号。
     *
     * @return 内地返回 11 位裸号；港澳台返回“区号+号码”全格式（台湾号码去掉前导 0）
     */
    public static String normalizePhone(String region, String rawPhone) {
        String phone = rawPhone == null ? "" : rawPhone.replaceAll("[\\s\\-]", "");
        switch (region) {
            case REGION_CN:
                if (!phone.matches("^1\\d{10}$")) {
                    throw new ServiceException("手机号格式不正确");
                }
                return phone;
            case REGION_HK:
                if (!phone.matches("^[4-9]\\d{7}$")) {
                    throw new ServiceException("香港手机号格式不正确");
                }
                return REGION_HK + phone;
            case REGION_MO:
                if (!phone.matches("^6\\d{7}$")) {
                    throw new ServiceException("澳门手机号格式不正确");
                }
                return REGION_MO + phone;
            case REGION_TW:
                // 台湾手机号 09 开头共 10 位；兼容用户带/不带前导 0 输入，存储统一去掉 0
                String normalized = phone.startsWith("0") ? phone.substring(1) : phone;
                if (!normalized.matches("^9\\d{8}$")) {
                    throw new ServiceException("台湾手机号格式不正确");
                }
                return REGION_TW + normalized;
            default:
                throw new ServiceException("暂不支持该手机号区号");
        }
    }
}
