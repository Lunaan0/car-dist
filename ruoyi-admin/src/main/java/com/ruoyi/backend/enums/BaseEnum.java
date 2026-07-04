package com.ruoyi.backend.enums;

/**
 * @author Liuwl
 * @since 2026/7/4
 */
public interface BaseEnum<T> {
    T getCode();
    String getMessage();
}
