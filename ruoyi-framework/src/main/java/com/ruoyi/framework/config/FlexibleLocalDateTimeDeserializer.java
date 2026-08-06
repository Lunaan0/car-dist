package com.ruoyi.framework.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 兼容管理端日期选择器和 App ISO 时间的 LocalDateTime 反序列化器。
 *
 * <p>管理端 Element 日期控件提交 {@code yyyy-MM-dd HH:mm:ss}，App 端部分页面则提交
 * {@code yyyy-MM-dd'T'HH:mm:ss}。两个格式都不包含时区，均按业务本地时间解析；统一在
 * Jackson 入参边界兼容，避免各 DTO 重复处理或因页面切换导致接口解析失败。</p>
 */
public class FlexibleLocalDateTimeDeserializer extends StdDeserializer<LocalDateTime> {

    private static final DateTimeFormatter ADMIN_DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public FlexibleLocalDateTimeDeserializer() {
        super(LocalDateTime.class);
    }

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String rawValue = parser.getValueAsString();
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        String value = rawValue.trim();
        try {
            return LocalDateTime.parse(value, ADMIN_DATE_TIME_FORMATTER);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (DateTimeParseException exception) {
                return (LocalDateTime) context.handleWeirdStringValue(
                    LocalDateTime.class,
                    value,
                    "时间格式必须为 yyyy-MM-dd HH:mm:ss 或 ISO-8601 本地时间格式"
                );
            }
        }
    }
}
