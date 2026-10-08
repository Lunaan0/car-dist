package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.server.entity.dto.AppStoreRenewalReminderQueryDTO;
import com.ruoyi.server.entity.vo.AppStoreMaintenanceReminderPageVO;
import com.ruoyi.server.entity.vo.AppStoreMaintenanceReminderSummaryVO;
import com.ruoyi.server.entity.vo.AppStoreMaintenanceReminderVO;
import com.ruoyi.server.entity.vo.AppStoreRenewalReminderPageVO;
import com.ruoyi.server.entity.vo.AppStoreRenewalReminderVO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarMaintenancePlanMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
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
 * 门店端提醒聚合服务。
 *
 * <p>保养提醒直接以生效保养计划的目标里程减当前登记里程作为数据事实来源，服务只负责
 * 门店数据范围和固定公里数区间的编排。展示文案、单位格式和徽章状态由 App 端处理，
 * 避免后端把页面表现层规则固化到接口中。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreReminderService {

    private static final String TAB_EXPIRING = "expiring";
    private static final String TAB_WITHIN_7 = "within7";
    private static final String TAB_WITHIN_30 = "within30";
    private static final String MILEAGE_RANGE_WITHIN_300 = "within300";
    private static final String MILEAGE_RANGE_301_TO_500 = "from301To500";
    private static final String MILEAGE_RANGE_501_TO_1000 = "from501To1000";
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

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ICarOrderService carOrderService;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderLicenseMapper carOrderLicenseMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private final CarMaintenancePlanMapper carMaintenancePlanMapper;
    private final CarInsurancePolicyMapper carInsurancePolicyMapper;

    public AppStoreMaintenanceReminderPageVO listMaintenanceReminders(Long managerUserId,
                                                                       AppStoreMaintenanceReminderQueryDTO queryDTO) {
        Long storeId = resolveStoreId(managerUserId);
        MaintenanceNormalizedQuery query = normalizeMaintenanceQuery(queryDTO);
        AppStoreMaintenanceReminderSummaryVO summary = carMaintenancePlanMapper
            .selectStoreMaintenanceReminderSummary(storeId);
        IPage<AppStoreMaintenanceReminderVO> page = carMaintenancePlanMapper.selectStoreMaintenanceReminderPage(
            new Page<>(query.pageNum(), query.pageSize()), storeId, query.mileageRange());
        return AppStoreMaintenanceReminderPageVO.builder()
            .total(page.getTotal())
            .pages(page.getPages())
            .current(Math.toIntExact(page.getCurrent()))
            .size(Math.toIntExact(page.getSize()))
            .within300Total(summary == null || summary.getWithin300Total() == null ? 0L : summary.getWithin300Total())
            .from301To500Total(summary == null || summary.getFrom301To500Total() == null ? 0L : summary.getFrom301To500Total())
            .from501To1000Total(summary == null || summary.getFrom501To1000Total() == null ? 0L : summary.getFrom501To1000Total())
            .records(page.getRecords() == null ? Collections.emptyList() : page.getRecords())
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

    private MaintenanceNormalizedQuery normalizeMaintenanceQuery(AppStoreMaintenanceReminderQueryDTO queryDTO) {
        AppStoreMaintenanceReminderQueryDTO safeQuery = queryDTO == null ? new AppStoreMaintenanceReminderQueryDTO() : queryDTO;
        int pageNum = PageUtils.normalizePageNum(safeQuery.getPageNum());
        int pageSize = PageUtils.normalizePageSize(safeQuery.getPageSize(), DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE);
        String mileageRange = StringUtils.defaultIfBlank(safeQuery.getMileageRange(), MILEAGE_RANGE_WITHIN_300);
        if (!MILEAGE_RANGE_WITHIN_300.equals(mileageRange)
            && !MILEAGE_RANGE_301_TO_500.equals(mileageRange)
            && !MILEAGE_RANGE_501_TO_1000.equals(mileageRange)) {
            throw new ServiceException("保养提醒里程区间不合法");
        }
        return new MaintenanceNormalizedQuery(pageNum, pageSize, mileageRange);
    }

    private List<CarOrder> listDeliveredStoreOrders(Long storeId) {
        List<CarOrder> orders = carOrderService.list(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getStoreId, storeId)
            .isNotNull(CarOrder::getDeliveredTime));
        return orders == null ? Collections.emptyList() : orders;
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

    private Long resolveCustomerUserId(CarOrder order) {
        if (order == null) {
            return null;
        }
        return order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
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

    private record MaintenanceNormalizedQuery(int pageNum, int pageSize, String mileageRange) { }

    private record PlateParts(String tag, String number) { }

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
                order.getId(),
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
            .orderId(candidate.orderId())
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
                                    Long orderId,
                                    int daysUntilExpiry,
                                    LocalDate expiryDate,
                                    String customerName,
                                    String customerTag,
                                    String customerId,
                                    String carModel,
                                    String expireDate,
                                    String avatar) { }
}
