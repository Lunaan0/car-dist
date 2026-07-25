package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderPageVO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.service.AppStoreReminderService;
import com.ruoyi.backend.service.ICarOrderService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserReminderSettingService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 门店端保养提醒聚合服务。
 *
 * <p>当前库里用于保养预警的核心字段是 {@link CarOrderInfo#getMaintenanceRemainingKm()}，
 * 表示距离下一次建议保养还剩多少公里；并没有独立的“保养到期日期”字段。因此本服务不会伪造日期，
 * 而是把页面需要的到期文案折算为“剩余/超出多少公里”，让门店端先拿到可信的可跟进列表。</p>
 *
 * <p>前端沿用 expiring / within7 / within30 三个标签。为了不改动现有页面入参，这里将它们映射为：
 * expiring = 已超提醒里程；within7 = 店长提醒阈值内；within30 = 阈值外但处于四倍阈值内的扩展关注范围。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreReminderServiceImpl implements AppStoreReminderService {

    private static final String TAB_EXPIRING = "expiring";
    private static final String TAB_WITHIN_7 = "within7";
    private static final String TAB_WITHIN_30 = "within30";

    private static final String BADGE_URGENT = "badge-urgent";
    private static final String BADGE_WARNING = "badge-warning";
    private static final String BADGE_NORMAL = "badge-normal";

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_MAINTENANCE_THRESHOLD_KM = 500;
    private static final int EXTENDED_WINDOW_MULTIPLIER = 4;

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistUserReminderSettingService reminderSettingService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderLicenseMapper carOrderLicenseMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;

    @Override
    public AppStoreMaintenanceReminderPageVO listMaintenanceReminders(Long managerUserId,
                                                                      AppStoreMaintenanceReminderQueryDTO queryDTO) {
        StoreContext context = resolveStoreContext(managerUserId);
        NormalizedQuery query = normalizeQuery(queryDTO, resolveMaintenanceThresholdKm(managerUserId));

        List<CarOrder> deliveredOrders = listDeliveredStoreOrders(context.storeId());
        if (deliveredOrders.isEmpty()) {
            return emptyPage(query.pageNum(), query.pageSize());
        }

        Map<Long, CarOrder> orderMap = deliveredOrders.stream()
            .filter(order -> order.getId() != null)
            .collect(Collectors.toMap(CarOrder::getId, order -> order, (left, right) -> left, LinkedHashMap::new));
        List<CarOrderInfo> orderInfos = listMaintenanceInfos(orderMap.keySet());
        if (orderInfos.isEmpty()) {
            return emptyPage(query.pageNum(), query.pageSize());
        }

        Map<Long, DistUser> customerMap = loadCustomerMap(orderMap.values());
        Map<Long, CarOrderLicense> licenseMap = loadLicenseMap(orderMap.keySet());
        Map<Long, CarVariant> variantMap = loadVariantMap(orderInfos);
        Map<Long, CarModel> modelMap = loadModelMap(variantMap.values());

        List<ReminderCandidate> allCandidates = buildCandidates(orderInfos, orderMap, customerMap, licenseMap, variantMap, modelMap, query.thresholdKm());
        if (allCandidates.isEmpty()) {
            return emptyPage(query.pageNum(), query.pageSize());
        }

        List<ReminderCandidate> filteredCandidates = allCandidates.stream()
            .filter(candidate -> matchesTab(candidate.remainingKm(), query))
            .sorted(Comparator
                .comparingInt(ReminderCandidate::severityRank)
                .thenComparingInt(ReminderCandidate::remainingKm)
                .thenComparing(ReminderCandidate::mileageUpdateTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ReminderCandidate::orderId, Comparator.nullsLast(Long::compareTo)))
            .collect(Collectors.toList());

        if (filteredCandidates.isEmpty()) {
            return emptyPage(query.pageNum(), query.pageSize());
        }

        long total = filteredCandidates.size();
        int fromIndex = Math.max((query.pageNum() - 1) * query.pageSize(), 0);
        int toIndex = Math.min(fromIndex + query.pageSize(), filteredCandidates.size());
        List<AppStoreMaintenanceReminderVO> records = fromIndex >= filteredCandidates.size()
            ? Collections.emptyList()
            : filteredCandidates.subList(fromIndex, toIndex).stream()
            .map(this::toReminderVO)
            .collect(Collectors.toList());

        long pages = total == 0 ? 0L : (total + query.pageSize() - 1L) / query.pageSize();
        return AppStoreMaintenanceReminderPageVO.builder()
            .total(total)
            .pages(pages)
            .current(query.pageNum())
            .size(query.pageSize())
            .records(records)
            .build();
    }

    private StoreContext resolveStoreContext(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return new StoreContext(store.getId(), store);
    }

    private int resolveMaintenanceThresholdKm(Long managerUserId) {
        DistUserReminderSetting setting = reminderSettingService.getOne(new LambdaQueryWrapper<DistUserReminderSetting>()
            .eq(DistUserReminderSetting::getUserId, managerUserId)
            .last("limit 1"));
        Integer configuredValue = setting == null ? null : setting.getMaintenanceKmBefore();
        return configuredValue == null || configuredValue <= 0 ? DEFAULT_MAINTENANCE_THRESHOLD_KM : configuredValue;
    }

    private NormalizedQuery normalizeQuery(AppStoreMaintenanceReminderQueryDTO queryDTO, int thresholdKm) {
        AppStoreMaintenanceReminderQueryDTO safeQuery = queryDTO == null ? new AppStoreMaintenanceReminderQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(safeQuery.getPageNum());
        int pageSize = PageUtils.normalizePageSize(safeQuery.getPageSize(), DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE);
        String tab = StringUtils.trimToEmpty(safeQuery.getTab());
        if (!TAB_EXPIRING.equals(tab) && !TAB_WITHIN_7.equals(tab) && !TAB_WITHIN_30.equals(tab)) {
            tab = TAB_EXPIRING;
        }
        int extendedThresholdKm = Math.max(thresholdKm + 1, thresholdKm * EXTENDED_WINDOW_MULTIPLIER);
        return new NormalizedQuery(pageNum, pageSize, tab, thresholdKm, extendedThresholdKm);
    }

    private List<CarOrder> listDeliveredStoreOrders(Long storeId) {
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, storeId)
            .isNotNull(CarOrder::getDeliveredTime));
        return orders == null ? Collections.emptyList() : orders;
    }

    private List<CarOrderInfo> listMaintenanceInfos(Set<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getOrderId, orderIds)
            .isNotNull(CarOrderInfo::getMaintenanceRemainingKm));
        return orderInfos == null ? Collections.emptyList() : orderInfos;
    }

    private Map<Long, DistUser> loadCustomerMap(Iterable<CarOrder> orders) {
        List<Long> customerIds = new ArrayList<>();
        for (CarOrder order : orders) {
            Long customerId = resolveCustomerUserId(order);
            if (customerId != null) {
                customerIds.add(customerId);
            }
        }
        if (customerIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return distUserService.listByIds(customerIds).stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toMap(DistUser::getId, user -> user, (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, CarOrderLicense> loadLicenseMap(Set<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrderLicense> licenses = carOrderLicenseMapper.selectList(new LambdaQueryWrapper<CarOrderLicense>()
            .in(CarOrderLicense::getOrderId, orderIds));
        if (licenses == null || licenses.isEmpty()) {
            return Collections.emptyMap();
        }
        return licenses.stream()
            .filter(item -> item.getOrderId() != null)
            .collect(Collectors.toMap(CarOrderLicense::getOrderId, item -> item, (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, CarVariant> loadVariantMap(List<CarOrderInfo> orderInfos) {
        Set<Long> variantIds = orderInfos.stream()
            .map(CarOrderInfo::getVariantId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        if (variantIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carVariantMapper.selectBatchIds(variantIds).stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toMap(CarVariant::getId, variant -> variant, (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, CarModel> loadModelMap(Iterable<CarVariant> variants) {
        Set<Long> modelIds = new java.util.LinkedHashSet<>();
        for (CarVariant variant : variants) {
            if (variant != null && variant.getModelId() != null) {
                modelIds.add(variant.getModelId());
            }
        }
        if (modelIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return carModelMapper.selectBatchIds(modelIds).stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toMap(CarModel::getId, model -> model, (left, right) -> left, LinkedHashMap::new));
    }

    private List<ReminderCandidate> buildCandidates(List<CarOrderInfo> orderInfos,
                                                    Map<Long, CarOrder> orderMap,
                                                    Map<Long, DistUser> customerMap,
                                                    Map<Long, CarOrderLicense> licenseMap,
                                                    Map<Long, CarVariant> variantMap,
                                                    Map<Long, CarModel> modelMap,
                                                    int thresholdKm) {
        List<ReminderCandidate> candidates = new ArrayList<>();
        for (CarOrderInfo orderInfo : orderInfos) {
            CarOrder order = orderMap.get(orderInfo.getOrderId());
            if (order == null) {
                continue;
            }
            Integer remainingKm = orderInfo.getMaintenanceRemainingKm();
            if (remainingKm == null) {
                continue;
            }
            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            CarOrderLicense license = licenseMap.get(order.getId());
            CarVariant variant = orderInfo.getVariantId() == null ? null : variantMap.get(orderInfo.getVariantId());
            CarModel model = variant == null || variant.getModelId() == null ? null : modelMap.get(variant.getModelId());
            PlateParts plateParts = splitPlateNo(license == null ? null : license.getPlateNo());

            candidates.add(new ReminderCandidate(
                order.getId(),
                remainingKm,
                resolveSeverityRank(remainingKm, thresholdKm),
                orderInfo.getMileageUpdateTime(),
                buildDisplayName(customer),
                plateParts.tag(),
                resolveDisplayIdentifier(plateParts, customer),
                buildCarModelText(model, variant),
                buildExpireDateText(remainingKm),
                buildExpireLabel(remainingKm, thresholdKm),
                buildExpireClass(remainingKm, thresholdKm),
                customer == null ? null : customer.getAvatar()
            ));
        }
        return candidates;
    }

    private boolean matchesTab(int remainingKm, NormalizedQuery query) {
        if (TAB_WITHIN_7.equals(query.tab())) {
            return remainingKm > 0 && remainingKm <= query.thresholdKm();
        }
        if (TAB_WITHIN_30.equals(query.tab())) {
            return remainingKm > query.thresholdKm() && remainingKm <= query.extendedThresholdKm();
        }
        return remainingKm <= 0;
    }

    private AppStoreMaintenanceReminderVO toReminderVO(ReminderCandidate candidate) {
        return AppStoreMaintenanceReminderVO.builder()
            .id(candidate.orderId())
            .customerName(candidate.customerName())
            .customerTag(candidate.customerTag())
            .customerId(candidate.customerId())
            .carModel(candidate.carModel())
            .expireDate(candidate.expireDate())
            .expireLabel(candidate.expireLabel())
            .expireClass(candidate.expireClass())
            .avatar(candidate.avatar())
            .build();
    }

    private AppStoreMaintenanceReminderPageVO emptyPage(int pageNum, int pageSize) {
        return AppStoreMaintenanceReminderPageVO.builder()
            .total(0L)
            .pages(0L)
            .current(pageNum)
            .size(pageSize)
            .records(Collections.emptyList())
            .build();
    }

    private Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
    }

    private int resolveSeverityRank(int remainingKm, int thresholdKm) {
        if (remainingKm <= 0) {
            return 0;
        }
        if (remainingKm <= thresholdKm) {
            return 1;
        }
        return 2;
    }

    private String buildDisplayName(DistUser customer) {
        if (customer == null) {
            return "客户";
        }
        if (StringUtils.isNotBlank(customer.getRealName())) {
            return customer.getRealName().trim();
        }
        if (StringUtils.isNotBlank(customer.getUsername())) {
            return customer.getUsername().trim();
        }
        return "客户";
    }

    private String resolveDisplayIdentifier(PlateParts plateParts, DistUser customer) {
        if (StringUtils.isNotBlank(plateParts.number())) {
            return plateParts.number();
        }
        return customer != null && customer.getId() != null ? String.valueOf(customer.getId()) : "";
    }

    private String buildCarModelText(CarModel model, CarVariant variant) {
        List<String> parts = new ArrayList<>(3);
        if (model != null && StringUtils.isNotBlank(model.getBrand())) {
            parts.add(model.getBrand().trim());
        }
        if (model != null && StringUtils.isNotBlank(model.getName())) {
            parts.add(model.getName().trim());
        }
        if (variant != null && StringUtils.isNotBlank(variant.getName())) {
            parts.add(variant.getName().trim());
        }
        return parts.isEmpty() ? "-" : String.join(" ", parts);
    }

    private String buildExpireDateText(int remainingKm) {
        if (remainingKm <= 0) {
            return "已超出" + Math.abs(remainingKm) + "km";
        }
        return "剩余" + remainingKm + "km";
    }

    private String buildExpireLabel(int remainingKm, int thresholdKm) {
        if (remainingKm <= 0) {
            return "已到期";
        }
        if (remainingKm <= thresholdKm) {
            return "优先跟进";
        }
        return "持续关注";
    }

    private String buildExpireClass(int remainingKm, int thresholdKm) {
        if (remainingKm <= 0) {
            return BADGE_URGENT;
        }
        if (remainingKm <= thresholdKm) {
            return BADGE_WARNING;
        }
        return BADGE_NORMAL;
    }

    private PlateParts splitPlateNo(String plateNo) {
        if (StringUtils.isBlank(plateNo)) {
            return new PlateParts("", "");
        }
        String normalizedPlate = plateNo.trim();
        if (normalizedPlate.length() <= 2) {
            return new PlateParts(normalizedPlate, "");
        }
        return new PlateParts(normalizedPlate.substring(0, 2), normalizedPlate.substring(2));
    }

    private record StoreContext(Long storeId, DistStore store) { }

    private record NormalizedQuery(int pageNum, int pageSize, String tab, int thresholdKm, int extendedThresholdKm) { }

    private record PlateParts(String tag, String number) { }

    private record ReminderCandidate(Long orderId,
                                     int remainingKm,
                                     int severityRank,
                                     LocalDateTime mileageUpdateTime,
                                     String customerName,
                                     String customerTag,
                                     String customerId,
                                     String carModel,
                                     String expireDate,
                                     String expireLabel,
                                     String expireClass,
                                     String avatar) { }
}
