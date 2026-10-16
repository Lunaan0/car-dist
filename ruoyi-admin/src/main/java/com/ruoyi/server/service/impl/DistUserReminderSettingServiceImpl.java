package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistUserReminderSetting;
import com.ruoyi.server.entity.dto.AppUserReminderSettingUpdateDTO;
import com.ruoyi.server.entity.vo.AppUserReminderSettingVO;
import com.ruoyi.server.mapper.DistUserReminderSettingMapper;
import com.ruoyi.server.entity.event.VehicleMaintenanceReminderSettingChangedEvent;
import com.ruoyi.server.service.IDistUserReminderSettingService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistUserReminderSettingServiceImpl extends ServiceImpl<DistUserReminderSettingMapper, DistUserReminderSetting> implements IDistUserReminderSettingService {

    private static final int DISABLED = 0;
    private static final int ENABLED = 1;
    private static final int DEFAULT_MONTHLY_PAYMENT_DAYS = 5;
    private static final int DEFAULT_MAINTENANCE_KM = 500;
    private static final Set<Integer> MONTHLY_PAYMENT_DAY_OPTIONS = Set.of(3, 5, 10);
    private static final Set<Integer> MAINTENANCE_KM_OPTIONS = Set.of(300, 500, 1000);
    private static final String ENABLED_TEXT = "已开启";
    private static final String DISABLED_TEXT = "未开启";
    private static final String SUBSCRIBED_TEXT = "已授权";
    private static final String UNSUBSCRIBED_TEXT = "未授权";
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public AppUserReminderSettingVO getReminderSetting(Long userId) {
        DistUserReminderSetting entity = getByUserId(userId);
        return entity == null ? buildEmptyVo(userId) : toVo(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AppUserReminderSettingVO saveReminderSetting(Long userId, AppUserReminderSettingUpdateDTO dto) {
        DistUserReminderSetting entity = getByUserId(userId);
        if (entity == null) {
            entity = new DistUserReminderSetting();
            entity.setUserId(userId);
        }
        if (dto.getMonthlyPaymentDaysBefore() != null
                && !MONTHLY_PAYMENT_DAY_OPTIONS.contains(dto.getMonthlyPaymentDaysBefore())) {
            throw new ServiceException("月供页面内提醒仅支持提前3、5或10天");
        }
        if (dto.getMaintenanceKmBefore() != null
                && !MAINTENANCE_KM_OPTIONS.contains(dto.getMaintenanceKmBefore())) {
            throw new ServiceException("车辆保养提醒仅支持提前300、500或1000公里");
        }
        entity.setMonthlyPaymentEnabled(resolveValue(dto.getMonthlyPaymentEnabled(),
            defaultMonthlyEnabled(entity.getMonthlyPaymentEnabled())));
        entity.setMonthlyPaymentDaysBefore(resolveValue(dto.getMonthlyPaymentDaysBefore(),
            normalizeMonthlyDays(entity.getMonthlyPaymentDaysBefore())));
        entity.setMaintenanceEnabled(resolveValue(dto.getMaintenanceEnabled(), entity.getMaintenanceEnabled()));
        entity.setMaintenanceKmBefore(resolveValue(dto.getMaintenanceKmBefore(),
            normalizeMaintenanceKm(entity.getMaintenanceKmBefore())));
        entity.setInsuranceEnabled(resolveValue(dto.getInsuranceEnabled(), entity.getInsuranceEnabled()));
        entity.setInsuranceDaysBefore(resolveValue(dto.getInsuranceDaysBefore(), entity.getInsuranceDaysBefore()));
        entity.setOrderProgressNotificationEnabled(resolveValue(dto.getOrderProgressNotificationEnabled(),
                defaultEnabled(entity.getOrderProgressNotificationEnabled())));
        entity.setLeadReminderEnabled(resolveValue(dto.getLeadReminderEnabled(), defaultEnabled(entity.getLeadReminderEnabled())));
        entity.setAfterSaleReminderEnabled(resolveValue(dto.getAfterSaleReminderEnabled(), defaultEnabled(entity.getAfterSaleReminderEnabled())));
        entity.setCommissionSettlementNotificationEnabled(resolveValue(dto.getCommissionSettlementNotificationEnabled(),
                defaultEnabled(entity.getCommissionSettlementNotificationEnabled())));
        entity.setPerformanceUpdateNotificationEnabled(resolveValue(dto.getPerformanceUpdateNotificationEnabled(),
                defaultEnabled(entity.getPerformanceUpdateNotificationEnabled())));
        entity.setSystemAnnouncementEnabled(resolveValue(dto.getSystemAnnouncementEnabled(), defaultEnabled(entity.getSystemAnnouncementEnabled())));
        entity.setBenefitNotificationEnabled(resolveValue(dto.getBenefitNotificationEnabled(), defaultEnabled(entity.getBenefitNotificationEnabled())));

        Integer wxSubscribeEnabled = resolveValue(dto.getWxSubscribeEnabled(), entity.getWxSubscribeEnabled());
        entity.setWxSubscribeEnabled(wxSubscribeEnabled);
        entity.setWxTemplateIds(joinTemplateIds(dto.getWxTemplateIds(), entity.getWxTemplateIds()));
        if (dto.getWxSubscribeEnabled() != null && dto.getWxSubscribeEnabled() == 1) {
            entity.setLastSubscribeTime(LocalDateTime.now());
        }

        if (entity.getId() == null) {
            save(entity);
        } else {
            updateById(entity);
        }
        // 阈值扩大或从关闭改为开启时，车辆可能已经处于提醒区间，因此保存设置后发布领域事件补评估。
        // 事件监听器在事务提交前同步执行：既保证设置和补评估共同提交或回滚，也避免提醒设置服务
        // 直接反向依赖保养计划服务，进而与统一消息服务形成 Bean 循环依赖。
        eventPublisher.publishEvent(new VehicleMaintenanceReminderSettingChangedEvent(userId));
        return toVo(entity);
    }

    @Override
    public AppUserReminderSettingVO recordWechatSubscribeAuthorization(Long userId, List<String> acceptedTemplateIds, String subscribeMode) {
        DistUserReminderSetting entity = getByUserId(userId);
        if (entity == null) {
            entity = new DistUserReminderSetting();
            entity.setUserId(userId);
        }
        // mock 模式也保存授权状态以便开发期验证完整链路；发送时会严格校验模式，不能跨环境复用该状态。
        entity.setWxSubscribeEnabled(1);
        entity.setWxSubscribeMode(subscribeMode);
        entity.setWxTemplateIds(mergeTemplateIds(acceptedTemplateIds, entity.getWxTemplateIds()));
        entity.setLastSubscribeTime(LocalDateTime.now());
        if (entity.getId() == null) {
            save(entity);
        } else {
            updateById(entity);
        }
        return toVo(entity);
    }

    @Override
    public void consumeWechatSubscribeAuthorization(Long userId, String templateId) {
        DistUserReminderSetting entity = getByUserId(userId);
        if (entity == null || !"wechat".equalsIgnoreCase(entity.getWxSubscribeMode())) {
            return;
        }
        List<String> templateIds = splitTemplateIds(entity.getWxTemplateIds());
        if (templateIds.isEmpty()) {
            entity.setWxSubscribeEnabled(DISABLED);
        } else {
            List<String> remainingTemplateIds = templateIds.stream()
                    .filter(item -> !templateId.equals(item))
                    .collect(Collectors.toList());
            entity.setWxTemplateIds(remainingTemplateIds.isEmpty() ? null : String.join(",", remainingTemplateIds));
            entity.setWxSubscribeEnabled(remainingTemplateIds.isEmpty() ? DISABLED : 1);
        }
        updateById(entity);
    }

    @Override
    public boolean isSalesmanNotificationEnabled(Long userId, String sceneCode) {
        DistUserReminderSetting setting = getByUserId(userId);
        if (setting == null) {
            return true;
        }
        if ("order".equals(sceneCode)) {
            return defaultEnabled(setting.getOrderProgressNotificationEnabled()) == ENABLED;
        }
        if ("lead".equals(sceneCode)) {
            return defaultEnabled(setting.getLeadReminderEnabled()) == ENABLED;
        }
        if ("after_sale".equals(sceneCode)) {
            return defaultEnabled(setting.getAfterSaleReminderEnabled()) == ENABLED;
        }
        if ("commission".equals(sceneCode)) {
            return defaultEnabled(setting.getCommissionSettlementNotificationEnabled()) == ENABLED;
        }
        if ("performance".equals(sceneCode)) {
            return defaultEnabled(setting.getPerformanceUpdateNotificationEnabled()) == ENABLED;
        }
        if ("system_announcement".equals(sceneCode)) {
            return defaultEnabled(setting.getSystemAnnouncementEnabled()) == ENABLED;
        }
        // 兼容旧的 reward 场景，新权益场景统一受“权益通知”开关控制。
        if ("benefit".equals(sceneCode) || "reward".equals(sceneCode)) {
            return defaultEnabled(setting.getBenefitNotificationEnabled()) == ENABLED;
        }
        return true;
    }

    private DistUserReminderSetting getByUserId(Long userId) {
        return getOne(Wrappers.<DistUserReminderSetting>lambdaQuery()
                .eq(DistUserReminderSetting::getUserId, userId)
                .last("limit 1"));
    }

    private AppUserReminderSettingVO toVo(DistUserReminderSetting entity) {
        Integer monthlyPaymentEnabled = defaultMonthlyEnabled(entity.getMonthlyPaymentEnabled());
        Integer maintenanceEnabled = safeInteger(entity.getMaintenanceEnabled());
        Integer insuranceEnabled = safeInteger(entity.getInsuranceEnabled());
        Integer wxSubscribeEnabled = safeInteger(entity.getWxSubscribeEnabled());
        return AppUserReminderSettingVO.builder()
                .id(entity.getId())
                .userId(entity.getUserId())
                .monthlyPaymentEnabled(monthlyPaymentEnabled)
                .monthlyPaymentStatusText(resolveEnabledText(monthlyPaymentEnabled))
                .monthlyPaymentDaysBefore(normalizeMonthlyDays(entity.getMonthlyPaymentDaysBefore()))
                .maintenanceEnabled(maintenanceEnabled)
                .maintenanceStatusText(resolveEnabledText(maintenanceEnabled))
                .maintenanceKmBefore(normalizeMaintenanceKm(entity.getMaintenanceKmBefore()))
                .insuranceEnabled(insuranceEnabled)
                .insuranceStatusText(resolveEnabledText(insuranceEnabled))
                .insuranceDaysBefore(safeInteger(entity.getInsuranceDaysBefore()))
                .wxSubscribeEnabled(wxSubscribeEnabled)
                .wxSubscribeStatusText(resolveSubscribeText(wxSubscribeEnabled))
                .wxTemplateIds(splitTemplateIds(entity.getWxTemplateIds()))
                .lastSubscribeTime(entity.getLastSubscribeTime())
                .orderProgressNotificationEnabled(defaultEnabled(entity.getOrderProgressNotificationEnabled()))
                .leadReminderEnabled(defaultEnabled(entity.getLeadReminderEnabled()))
                .afterSaleReminderEnabled(defaultEnabled(entity.getAfterSaleReminderEnabled()))
                .commissionSettlementNotificationEnabled(defaultEnabled(entity.getCommissionSettlementNotificationEnabled()))
                .performanceUpdateNotificationEnabled(defaultEnabled(entity.getPerformanceUpdateNotificationEnabled()))
                .systemAnnouncementEnabled(defaultEnabled(entity.getSystemAnnouncementEnabled()))
                .benefitNotificationEnabled(defaultEnabled(entity.getBenefitNotificationEnabled()))
                .build();
    }

    private AppUserReminderSettingVO buildEmptyVo(Long userId) {
        return AppUserReminderSettingVO.builder()
                .id(null)
                .userId(userId)
                .monthlyPaymentEnabled(ENABLED)
                .monthlyPaymentStatusText(ENABLED_TEXT)
                .monthlyPaymentDaysBefore(DEFAULT_MONTHLY_PAYMENT_DAYS)
                .maintenanceEnabled(DISABLED)
                .maintenanceStatusText(DISABLED_TEXT)
                .maintenanceKmBefore(DEFAULT_MAINTENANCE_KM)
                .insuranceEnabled(DISABLED)
                .insuranceStatusText(DISABLED_TEXT)
                .insuranceDaysBefore(DISABLED)
                .wxSubscribeEnabled(DISABLED)
                .wxSubscribeStatusText(UNSUBSCRIBED_TEXT)
                .wxTemplateIds(Collections.emptyList())
                .lastSubscribeTime(null)
                .orderProgressNotificationEnabled(1)
                .leadReminderEnabled(1)
                .afterSaleReminderEnabled(1)
                .commissionSettlementNotificationEnabled(1)
                .performanceUpdateNotificationEnabled(1)
                .systemAnnouncementEnabled(1)
                .benefitNotificationEnabled(1)
                .build();
    }

    private Integer resolveValue(Integer value, Integer defaultValue) {
        return value != null ? value : defaultValue;
    }

    private Integer safeInteger(Integer value) {
        return value == null ? DISABLED : value;
    }

    private Integer normalizeMaintenanceKm(Integer value) {
        return value == null || !MAINTENANCE_KM_OPTIONS.contains(value) ? DEFAULT_MAINTENANCE_KM : value;
    }

    private Integer defaultEnabled(Integer value) {
        return value == null ? 1 : value;
    }

    private Integer defaultMonthlyEnabled(Integer value) {
        return value == null ? ENABLED : value;
    }

    private Integer normalizeMonthlyDays(Integer value) {
        // Set.of 创建的不可变集合不接受 null；历史空值回退到默认提醒天数。
        return value == null || !MONTHLY_PAYMENT_DAY_OPTIONS.contains(value)
                ? DEFAULT_MONTHLY_PAYMENT_DAYS : value;
    }

    private String resolveEnabledText(Integer enabled) {
        return Integer.valueOf(1).equals(enabled) ? ENABLED_TEXT : DISABLED_TEXT;
    }

    private String resolveSubscribeText(Integer enabled) {
        return Integer.valueOf(1).equals(enabled) ? SUBSCRIBED_TEXT : UNSUBSCRIBED_TEXT;
    }

    private String joinTemplateIds(List<String> templateIds, String currentValue) {
        if (templateIds == null) {
            return currentValue;
        }
        List<String> filtered = templateIds.stream()
                .filter(item -> item != null && !item.trim().isEmpty())
                .map(String::trim)
                .collect(Collectors.toList());
        return filtered.isEmpty() ? null : String.join(",", filtered);
    }

    private String mergeTemplateIds(List<String> templateIds, String currentValue) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(splitTemplateIds(currentValue));
        if (templateIds != null) {
            templateIds.stream()
                    .filter(item -> item != null && !item.trim().isEmpty())
                    .map(String::trim)
                    .forEach(merged::add);
        }
        return merged.isEmpty() ? null : String.join(",", merged);
    }

    private List<String> splitTemplateIds(String templateIds) {
        if (templateIds == null || templateIds.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(templateIds.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .collect(Collectors.toList());
    }
}
