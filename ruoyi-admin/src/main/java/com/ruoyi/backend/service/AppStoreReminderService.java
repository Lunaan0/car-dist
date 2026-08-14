package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.backend.entity.dto.AppStoreRenewalReminderQueryDTO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderPageVO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderVO;
import com.ruoyi.backend.entity.vo.AppStoreRenewalReminderPageVO;
import com.ruoyi.backend.entity.vo.AppStoreRenewalReminderVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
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
public class AppStoreReminderService {

    private static final String TAB_EXPIRING = "expiring";
    private static final String TAB_WITHIN_7 = "within7";
    private static final String TAB_WITHIN_30 = "within30";
    private static final String TIME_RANGE_WITHIN_7 = "within7";
    private static final String TIME_RANGE_WITHIN_30 = "within30";
    private static final String TIME_RANGE_AFTER_30 = "after30";

    /** 保险台账的实际状态编码，需与 CarInsuranceServiceImpl 保持一致。 */
    private static final String POLICY_STATUS_EFFECTIVE = "effective";
    private static final String POLICY_STATUS_EXPIRED = "expired";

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
    private final CarInsurancePolicyMapper carInsurancePolicyMapper;

    public AppStoreMaintenanceReminderPageVO listMaintenanceReminders(Long managerUserId,
                                                                      AppStoreMaintenanceReminderQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        NormalizedQuery query = normalizeQuery(queryDTO, resolveMaintenanceThresholdKm(managerUserId));

        List<CarOrder> deliveredOrders = listDeliveredStoreOrders(storeId);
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
        long offset = ((long) query.pageNum() - 1L) * query.pageSize();
        int fromIndex = offset >= filteredCandidates.size() ? filteredCandidates.size() : (int) offset;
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

    private Long resolveStoreId(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null
            || Boolean.TRUE.equals(manager.getStatus())) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return store.getId();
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
        long extendedThreshold = Math.max((long) thresholdKm + 1L,
            (long) thresholdKm * EXTENDED_WINDOW_MULTIPLIER);
        int extendedThresholdKm = (int) Math.min(extendedThreshold, Integer.MAX_VALUE);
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
            return "已超出" + Math.abs((long) remainingKm) + "km";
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

    // ==================== 续保提醒 ====================

    /**
     * 门店端续保提醒分页查询。
     *
     * <p>基于 {@code car_insurance_policy.expiry_date} 字段，按剩余天数筛选即将到期的保单。
     * 返回门店提醒页面直接使用的展示结构。tab 取值：
     * <ul>
     *   <li>expiring：已过期或 ≤7 天到期</li>
     *   <li>within7：今天至 7 天内到期</li>
     *   <li>within30：今天至 30 天内到期</li>
     *   <li>after30：30 天之后到期</li>
     * </ul>
     */
    public AppStoreRenewalReminderPageVO listRenewalReminders(Long managerUserId,
                                                               AppStoreRenewalReminderQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        RenewalNormalizedQuery query = normalizeRenewalQuery(queryDTO);

        // 查询门店已交付订单
        List<CarOrder> deliveredOrders = listDeliveredStoreOrders(storeId);
        if (deliveredOrders.isEmpty()) {
            return emptyRenewalPage(query.pageNum(), query.pageSize());
        }

        Map<Long, CarOrder> orderMap = deliveredOrders.stream()
            .filter(order -> order.getId() != null)
            .collect(Collectors.toMap(CarOrder::getId, order -> order, (left, right) -> left, LinkedHashMap::new));

        // 查询这些订单关联的有效保单
        List<CarInsurancePolicy> policies = listRenewalPolicies(orderMap.keySet());
        if (policies.isEmpty()) {
            return emptyRenewalPage(query.pageNum(), query.pageSize());
        }

        Map<Long, DistUser> customerMap = loadCustomerMap(orderMap.values());
        Map<Long, CarOrderLicense> licenseMap = loadLicenseMap(orderMap.keySet());
        Map<Long, CarOrderInfo> orderInfoMap = loadOrderInfoMap(orderMap.keySet());
        Map<Long, CarVariant> variantMap = loadVariantMapFromOrderInfos(orderInfoMap.values());
        Map<Long, CarModel> modelMap = loadModelMap(variantMap.values());

        LocalDate today = LocalDate.now();
        List<RenewalCandidate> allCandidates = buildRenewalCandidates(
            policies, orderMap, customerMap, licenseMap, orderInfoMap, variantMap, modelMap, today);

        if (allCandidates.isEmpty()) {
            return emptyRenewalPage(query.pageNum(), query.pageSize());
        }

        // 按 tab 筛选
        List<RenewalCandidate> filteredCandidates = allCandidates.stream()
            .filter(candidate -> matchesRenewalTab(candidate.daysUntilExpiry(), query))
            .sorted(Comparator
                .comparingInt(RenewalCandidate::daysUntilExpiry)
                .thenComparing(RenewalCandidate::policyId, Comparator.nullsLast(Long::compareTo)))
            .collect(Collectors.toList());

        if (filteredCandidates.isEmpty()) {
            return emptyRenewalPage(query.pageNum(), query.pageSize());
        }

        long total = filteredCandidates.size();
        long offset = ((long) query.pageNum() - 1L) * query.pageSize();
        int fromIndex = offset >= filteredCandidates.size() ? filteredCandidates.size() : (int) offset;
        int toIndex = Math.min(fromIndex + query.pageSize(), filteredCandidates.size());
        List<AppStoreRenewalReminderVO> records = fromIndex >= filteredCandidates.size()
            ? Collections.emptyList()
            : filteredCandidates.subList(fromIndex, toIndex).stream()
            .map(this::toRenewalReminderVO)
            .collect(Collectors.toList());

        long pages = total == 0 ? 0L : (total + query.pageSize() - 1L) / query.pageSize();
        return AppStoreRenewalReminderPageVO.builder()
            .total(total)
            .pages(pages)
            .current(query.pageNum())
            .size(query.pageSize())
            .records(records)
            .build();
    }

    /**
     * 查询订单关联的可续保保单。
     *
     * <p>已到期保单仍需进入“即将到期”页签供门店跟进，因此同时保留 effective 与 expired。
     * 草稿和已取消保单不具备续保提醒业务意义，必须排除。</p>
     */
    private List<CarInsurancePolicy> listRenewalPolicies(Set<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<CarInsurancePolicy> policies = carInsurancePolicyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
            .in(CarInsurancePolicy::getOrderId, orderIds)
            .isNotNull(CarInsurancePolicy::getExpiryDate)
            .in(CarInsurancePolicy::getStatus, POLICY_STATUS_EFFECTIVE, POLICY_STATUS_EXPIRED));
        return policies == null ? Collections.emptyList() : policies;
    }

    /** 加载订单详情映射（用于获取 variantId） */
    private Map<Long, CarOrderInfo> loadOrderInfoMap(Set<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CarOrderInfo> orderInfos = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getOrderId, orderIds));
        if (orderInfos == null || orderInfos.isEmpty()) {
            return Collections.emptyMap();
        }
        return orderInfos.stream()
            .filter(info -> info.getOrderId() != null)
            .collect(Collectors.toMap(CarOrderInfo::getOrderId, info -> info, (left, right) -> left, LinkedHashMap::new));
    }

    /** 从订单详情加载车型版本映射 */
    private Map<Long, CarVariant> loadVariantMapFromOrderInfos(Collection<CarOrderInfo> orderInfos) {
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

    /** 构建续保提醒候选列表 */
    private List<RenewalCandidate> buildRenewalCandidates(List<CarInsurancePolicy> policies,
                                                           Map<Long, CarOrder> orderMap,
                                                           Map<Long, DistUser> customerMap,
                                                           Map<Long, CarOrderLicense> licenseMap,
                                                           Map<Long, CarOrderInfo> orderInfoMap,
                                                           Map<Long, CarVariant> variantMap,
                                                           Map<Long, CarModel> modelMap,
                                                           LocalDate today) {
        List<RenewalCandidate> candidates = new ArrayList<>();
        for (CarInsurancePolicy policy : policies) {
            CarOrder order = orderMap.get(policy.getOrderId());
            if (order == null) {
                continue;
            }
            LocalDate expiryDate = policy.getExpiryDate();
            if (expiryDate == null) {
                continue;
            }
            int daysUntilExpiry = (int) ChronoUnit.DAYS.between(today, expiryDate);

            DistUser customer = customerMap.get(resolveCustomerUserId(order));
            CarOrderLicense license = licenseMap.get(order.getId());
            CarOrderInfo orderInfo = orderInfoMap.get(order.getId());
            CarVariant variant = orderInfo == null || orderInfo.getVariantId() == null ? null : variantMap.get(orderInfo.getVariantId());
            CarModel model = variant == null || variant.getModelId() == null ? null : modelMap.get(variant.getModelId());
            PlateParts plateParts = splitPlateNo(license == null ? null : license.getPlateNo());

            candidates.add(new RenewalCandidate(
                policy.getId(),
                daysUntilExpiry,
                expiryDate,
                buildDisplayName(customer),
                plateParts.tag(),
                resolveDisplayIdentifier(plateParts, customer),
                buildCarModelText(model, variant),
                expiryDate.toString(),
                customer == null ? null : customer.getAvatar()
            ));
        }
        return candidates;
    }

    /** 判断候选是否匹配当前 tab */
    private boolean matchesRenewalTab(int daysUntilExpiry, RenewalNormalizedQuery query) {
        // timeRange 用于“30 天优先”页面，tab 则继续兼容旧版三个筛选分组。
        if (TIME_RANGE_WITHIN_7.equals(query.timeRange())) {
            return daysUntilExpiry >= 0 && daysUntilExpiry <= 7;
        }
        if (TIME_RANGE_WITHIN_30.equals(query.timeRange())) {
            return daysUntilExpiry >= 0 && daysUntilExpiry <= 30;
        }
        if (TIME_RANGE_AFTER_30.equals(query.timeRange())) {
            return daysUntilExpiry > 30;
        }
        if (TAB_WITHIN_7.equals(query.tab())) {
            return daysUntilExpiry >= 0 && daysUntilExpiry <= 7;
        }
        if (TAB_WITHIN_30.equals(query.tab())) {
            return daysUntilExpiry > 7 && daysUntilExpiry <= 30;
        }
        // expiring: 已过期或 ≤7 天
        return daysUntilExpiry <= 7;
    }

    /** 转换为续保提醒 VO */
    private AppStoreRenewalReminderVO toRenewalReminderVO(RenewalCandidate candidate) {
        return AppStoreRenewalReminderVO.builder()
            .id(candidate.policyId())
            .customerName(candidate.customerName())
            .customerTag(candidate.customerTag())
            .customerId(candidate.customerId())
            .carModel(candidate.carModel())
            .expireDate(candidate.expireDate())
            .expireLabel(buildRenewalExpireLabel(candidate.daysUntilExpiry()))
            .expireClass(buildRenewalExpireClass(candidate.daysUntilExpiry()))
            .avatar(candidate.avatar())
            .build();
    }

    /** 构建续保徽章文案 */
    private String buildRenewalExpireLabel(int daysUntilExpiry) {
        if (daysUntilExpiry < 0) {
            return "已过期" + Math.abs(daysUntilExpiry) + "天";
        }
        if (daysUntilExpiry == 0) {
            return "今日到期";
        }
        return daysUntilExpiry + "天内";
    }

    /** 构建续保徽章样式 */
    private String buildRenewalExpireClass(int daysUntilExpiry) {
        if (daysUntilExpiry <= 0) {
            return BADGE_URGENT;
        }
        if (daysUntilExpiry <= 7) {
            return BADGE_WARNING;
        }
        return BADGE_NORMAL;
    }

    /** 空续保提醒分页 */
    private AppStoreRenewalReminderPageVO emptyRenewalPage(int pageNum, int pageSize) {
        return AppStoreRenewalReminderPageVO.builder()
            .total(0L)
            .pages(0L)
            .current(pageNum)
            .size(pageSize)
            .records(Collections.emptyList())
            .build();
    }

    /** 续保查询参数归一化 */
    private RenewalNormalizedQuery normalizeRenewalQuery(AppStoreRenewalReminderQueryDTO queryDTO) {
        AppStoreRenewalReminderQueryDTO safeQuery = queryDTO == null ? new AppStoreRenewalReminderQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(safeQuery.getPageNum());
        int pageSize = PageUtils.normalizePageSize(safeQuery.getPageSize(), DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE);
        String tab = StringUtils.trimToEmpty(safeQuery.getTab());
        if (!TAB_EXPIRING.equals(tab) && !TAB_WITHIN_7.equals(tab) && !TAB_WITHIN_30.equals(tab)) {
            tab = TAB_EXPIRING;
        }
        String timeRange = StringUtils.trimToEmpty(safeQuery.getTimeRange());
        if (!TIME_RANGE_WITHIN_7.equals(timeRange)
            && !TIME_RANGE_WITHIN_30.equals(timeRange)
            && !TIME_RANGE_AFTER_30.equals(timeRange)) {
            timeRange = "";
        }
        return new RenewalNormalizedQuery(pageNum, pageSize, tab, timeRange);
    }

    private record RenewalNormalizedQuery(int pageNum, int pageSize, String tab, String timeRange) { }

    private record RenewalCandidate(Long policyId,
                                    int daysUntilExpiry,
                                    LocalDate expiryDate,
                                    String customerName,
                                    String customerTag,
                                    String customerId,
                                    String carModel,
                                    String expireDate,
                                    String avatar) { }
}
