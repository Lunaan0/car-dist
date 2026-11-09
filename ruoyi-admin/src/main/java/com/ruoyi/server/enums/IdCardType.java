package com.ruoyi.server.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.server.utils.AppIdentityProfileSupport;
import lombok.Getter;

/**
 * App 注册支持的实名证件类型。
 *
 * <p>历史数据与内地用户不传该字段时视为内地居民身份证。港澳台证件暂无权威联网核验通道，
 * 校验仅覆盖格式，配合人工审核流程使用。</p>
 */
@Getter
public enum IdCardType implements BaseEnum<String> {
    MAINLAND_ID("MAINLAND_ID", "内地居民身份证"),
    HK_MO_PERMIT("HK_MO_PERMIT", "港澳居民来往内地通行证"),
    TW_PERMIT("TW_PERMIT", "台湾居民来往大陆通行证"),
    RESIDENCE_PERMIT("RESIDENCE_PERMIT", "港澳台居民居住证");

    @JsonValue
    @EnumValue
    private final String code;
    private final String message;

    IdCardType(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 解析客户端传入的证件类型；空值按内地身份证处理，非法值直接拒绝。
     */
    public static IdCardType normalize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return MAINLAND_ID;
        }
        String value = raw.trim().toUpperCase();
        for (IdCardType type : values()) {
            if (type.code.equals(value)) {
                return type;
            }
        }
        throw new ServiceException("证件类型不正确");
    }

    /**
     * 按证件类型校验证件号格式，返回规范化后的号码（统一大写）。
     */
    public String validateCardNo(String rawCardNo) {
        String cardNo = rawCardNo == null ? "" : rawCardNo.trim().toUpperCase();
        switch (this) {
            case MAINLAND_ID:
                if (!AppIdentityProfileSupport.isValidIdCardNo(cardNo)) {
                    throw new ServiceException("身份证号格式不正确");
                }
                break;
            case HK_MO_PERMIT:
                // 回乡证号码为 H/M + 8 位；证面另列的两位换证次数不属于证件号码。
                if (!cardNo.matches("^[HM]\\d{8}$")) {
                    throw new ServiceException("港澳居民来往内地通行证号码格式不正确");
                }
                break;
            case TW_PERMIT:
                // 台胞证：8 位数字
                if (!cardNo.matches("^\\d{8}$")) {
                    throw new ServiceException("台湾居民来往大陆通行证号码格式不正确");
                }
                break;
            case RESIDENCE_PERMIT:
                // 港澳台居民居住证：18 位，地址码分别为 810000/820000/830000，校验位算法同内地身份证。
                if (!cardNo.matches("^(810000|820000|830000)\\d{11}[0-9X]$") || !AppIdentityProfileSupport.isValidIdCardNo(cardNo)) {
                    throw new ServiceException("港澳台居民居住证号码格式不正确");
                }
                break;
            default:
                throw new ServiceException("证件类型不正确");
        }
        return cardNo;
    }
}
