package com.ruoyi.backend.utils;

import com.ruoyi.backend.enums.BaseEnum;

import java.util.Arrays;
import java.util.Objects;

/**
 * 枚举工具类 - 统一处理所有枚举的通用方法
 * @author Liuwl
 * @since 2026/7/4
 */
public class EnumUtils {
    
    /**
     * 根据 code 获取枚举
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> E getByCode(Class<E> enumClass, T code) {
        if (code == null || enumClass == null) {
            return null;
        }
        return Arrays.stream(enumClass.getEnumConstants())
                .filter(e -> Objects.equals(code, e.getCode()))
                .findFirst()
                .orElse(null);
    }
    
    /**
     * 根据 message 获取枚举
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> E getByMessage(Class<E> enumClass, String message) {
        if (message == null || enumClass == null) {
            return null;
        }
        return Arrays.stream(enumClass.getEnumConstants())
                .filter(e -> message.equals(e.getMessage()))
                .findFirst()
                .orElse(null);
    }
    
    /**
     * 根据 code 获取 message
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> String getMessageByCode(Class<E> enumClass, T code) {
        E e = getByCode(enumClass, code);
        return e != null ? e.getMessage() : null;
    }
    
    /**
     * 根据 message 获取 code
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> T getCodeByMessage(Class<E> enumClass, String message) {
        E e = getByMessage(enumClass, message);
        return e != null ? e.getCode() : null;
    }
    
    /**
     * 判断 code 是否存在
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> boolean isExist(Class<E> enumClass, T code) {
        return getByCode(enumClass, code) != null;
    }
    
    /**
     * 判断 code 和 message 是否匹配
     */
    public static <E extends Enum<E> & BaseEnum<T>, T> boolean isMatch(Class<E> enumClass, T code, String message) {
        if (code == null || message == null || enumClass == null) {
            return false;
        }
        return Arrays.stream(enumClass.getEnumConstants())
                .anyMatch(e -> Objects.equals(code, e.getCode()) && message.equals(e.getMessage()));
    }
}