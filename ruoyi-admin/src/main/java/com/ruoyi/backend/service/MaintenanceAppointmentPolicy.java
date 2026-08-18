package com.ruoyi.backend.service;

import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/** 上门维保可预约日期与时段的统一服务端口径。 */
@Component
public class MaintenanceAppointmentPolicy {
    public static final List<String> SLOTS = List.of("09:00", "10:30", "14:00", "15:30", "17:00");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    /** 首次预约保持原业务口径：只能选择含今天在内的未来五天和平台固定时段。 */
    public LocalDateTime validateInitialBooking(LocalDate date, String time) {
        LocalDate today = LocalDate.now();
        String normalizedTime = time == null ? null : time.trim();
        if (date == null || normalizedTime == null || !SLOTS.contains(normalizedTime)) {
            throw new ServiceException("预约时段无效，请重新选择");
        }
        if (date.isBefore(today) || date.isAfter(today.plusDays(4))) {
            throw new ServiceException("预约日期仅支持今天起未来 5 天");
        }
        LocalDateTime start = LocalDateTime.of(date, LocalTime.parse(normalizedTime, TIME_FORMATTER));
        if (!start.isAfter(LocalDateTime.now())) {
            throw new ServiceException("所选预约时段已过，请重新选择");
        }
        return start;
    }

    /**
     * 改期允许选择任意未来日期和精确到分钟的时间，不再沿用首次预约的五天、固定时段限制。
     * 服务端仍以自己的当前时间做最终校验，避免设备时间不准或弹窗停留过久后提交过期时间。
     */
    public LocalDateTime validateChange(LocalDate date, String time) {
        String normalizedTime = time == null ? null : time.trim();
        if (date == null || normalizedTime == null || normalizedTime.isEmpty()) {
            throw new ServiceException("拟改预约时间无效，请重新选择");
        }
        LocalDateTime start;
        try {
            start = LocalDateTime.of(date, LocalTime.parse(normalizedTime, TIME_FORMATTER));
        } catch (DateTimeParseException exception) {
            throw new ServiceException("拟改预约时间无效，请重新选择");
        }
        if (!start.isAfter(LocalDateTime.now())) {
            throw new ServiceException("拟改预约时间必须晚于当前时间");
        }
        return start;
    }

    /** 历史订单可能保存成“09:00-11:00”，计算状态边界时只取开始时间。 */
    public LocalDateTime parseExisting(LocalDate date, String time) {
        if (date == null || time == null || time.isBlank()) {
            return null;
        }
        String value = time.trim();
        int separator = value.indexOf('-');
        if (separator > 0) {
            value = value.substring(0, separator).trim();
        }
        try {
            return LocalDateTime.of(date, LocalTime.parse(value, TIME_FORMATTER));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
