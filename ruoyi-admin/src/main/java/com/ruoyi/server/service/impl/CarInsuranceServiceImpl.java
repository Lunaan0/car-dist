package com.ruoyi.server.service.impl;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.CarInsuranceCoverageItem;
import com.ruoyi.server.entity.domain.CarInsuranceEvent;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarInsuranceProduct;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.InsuranceClaimSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceCoverageItemSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceFollowupSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceMaterialSaveDTO;
import com.ruoyi.server.entity.dto.InsurancePolicySaveDTO;
import com.ruoyi.server.entity.dto.InsuranceProductSaveDTO;
import com.ruoyi.server.entity.dto.NewCarInsuranceCalculationDTO;
import com.ruoyi.server.entity.vo.InsurancePolicyVO;
import com.ruoyi.server.entity.vo.InsuranceDashboardVO;
import com.ruoyi.server.enums.PaymentBizType;
import com.ruoyi.server.entity.vo.InsuranceMaterialVO;
import com.ruoyi.server.entity.vo.InsuranceProductVO;
import com.ruoyi.server.entity.vo.InsuranceCoverageItemVO;
import com.ruoyi.server.entity.vo.InsuranceClaimVO;
import com.ruoyi.server.entity.vo.InsurancePolicyOrderOptionVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.mapper.CarInsuranceEventMapper;
import com.ruoyi.server.mapper.CarInsuranceCoverageItemMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarInsuranceProductMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.service.ICarInsuranceService;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;
import com.ruoyi.server.service.IDistBusinessAttributionSnapshotService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.IDistDepartmentTaskService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.server.utils.NewCarInsuranceCalculatorSupport;
import lombok.RequiredArgsConstructor;
import com.ruoyi.common.utils.bean.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 三表收敛后的保险服务：产品、保单、保单动态。 */
@Service
@RequiredArgsConstructor
public class CarInsuranceServiceImpl implements ICarInsuranceService {
    private static final String EVENT_RENEWAL = "renewal";
    private static final String EVENT_CLAIM = "claim";
    private static final String NEW_CAR_CALCULATION_VERSION = "new_car_v1";
    private static final String POLICY_STATUS_DRAFT = "draft";
    private static final String POLICY_STATUS_EFFECTIVE = "effective";
    private static final String POLICY_STATUS_EXPIRED = "expired";
    private static final String POLICY_STATUS_CANCELLED = "cancelled";
    private static final String POLICY_KIND_INITIAL = "initial";
    private static final String POLICY_KIND_RENEWAL = "renewal";
    private static final String POLICY_KIND_LEGACY = "legacy";
    private static final String PAYMENT_SOURCE_CAR_FINAL = "car_final_payment";
    private static final String PAYMENT_SOURCE_INSURANCE = "insurance_payment";
    private static final DateTimeFormatter POLICY_NO_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final int COVERAGE_ITEM_CODE_MAX_RETRIES = 3;
    private final CarInsuranceProductMapper productMapper;
    private final CarInsuranceCoverageItemMapper coverageItemMapper;
    private final CarInsurancePolicyMapper policyMapper;
    private final CarInsuranceEventMapper eventMapper;
    private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper;
    private final ObjectMapper objectMapper;
    private final DepartmentTaskScopePolicy departmentTaskScopePolicy;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final IBusinessOutboxService outboxService;
    private final IDistUserService distUserService;
    private final CarVariantMapper variantMapper;
    private final CarModelMapper modelMapper;
    private final IDistDepartmentTaskService orderDepartmentTaskService;

    @Override
    public IPage<InsuranceProductVO> listProducts(Integer pageNum, Integer pageSize, String keyword, String status) {
        IPage<CarInsuranceProduct> page = productMapper.selectPage(new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 10, 50)), new LambdaQueryWrapper<CarInsuranceProduct>()
            .eq(StringUtils.hasText(status), CarInsuranceProduct::getStatus, status)
            .and(StringUtils.hasText(keyword), w -> w.like(CarInsuranceProduct::getInsurerName, keyword).or().like(CarInsuranceProduct::getProductName, keyword))
            .orderByDesc(CarInsuranceProduct::getUpdateTime));
        return page.convert(item -> BeanUtils.copyTo(item, new InsuranceProductVO()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<InsuranceProductVO> listEnabledProductsForApp() {
        List<CarInsuranceProduct> products = productMapper.selectList(new LambdaQueryWrapper<CarInsuranceProduct>()
                .eq(CarInsuranceProduct::getStatus, "enabled")
                .orderByDesc(CarInsuranceProduct::getUpdateTime));
        if (products == null || products.isEmpty()) {
            return Collections.emptyList();
        }

        List<CarInsuranceCoverageItem> coverageItems = coverageItemMapper.selectList(
            new LambdaQueryWrapper<CarInsuranceCoverageItem>());
        if (coverageItems == null || coverageItems.isEmpty()) {
            return products.stream()
                .map(item -> BeanUtils.copyTo(item, new InsuranceProductVO()))
                .collect(Collectors.toList());
        }

        Map<String, CarInsuranceCoverageItem> coverageByCode = new LinkedHashMap<>();
        Map<String, CarInsuranceCoverageItem> coverageByName = new LinkedHashMap<>();
        Set<String> ambiguousCodes = new HashSet<>();
        Set<String> ambiguousNames = new HashSet<>();
        for (CarInsuranceCoverageItem coverageItem : coverageItems) {
            if (coverageItem == null || coverageItem.getId() == null) {
                continue;
            }
            indexUniqueCoverageItem(coverageByCode, ambiguousCodes, coverageItem.getItemCode(), coverageItem);
            indexUniqueCoverageItem(coverageByName, ambiguousNames, coverageItem.getItemName(), coverageItem);
        }

        return products.stream()
            .map(product -> {
                String normalizedConfig = normalizeLegacyCoverageItemIds(product, coverageByCode, coverageByName,
                    ambiguousCodes, ambiguousNames);
                if (!Objects.equals(normalizedConfig, product.getCoverageConfigJson())) {
                    product.setCoverageConfigJson(normalizedConfig);
                    productMapper.updateById(product);
                }
                return BeanUtils.copyTo(product, new InsuranceProductVO());
            })
            .collect(Collectors.toList());
    }

    private void indexUniqueCoverageItem(Map<String, CarInsuranceCoverageItem> index, Set<String> ambiguousKeys,
                                         String key, CarInsuranceCoverageItem coverageItem) {
        if (!StringUtils.hasText(key) || ambiguousKeys.contains(key)) {
            return;
        }
        CarInsuranceCoverageItem existing = index.putIfAbsent(key, coverageItem);
        if (existing != null && !Objects.equals(existing.getId(), coverageItem.getId())) {
            index.remove(key);
            ambiguousKeys.add(key);
        }
    }

    /**
     * 兼容早期直接保存 JSON 的保险方案。旧配置没有 coverageItemId 时，按编码补齐；编码无法唯一匹配时，
     * 仅允许使用唯一的完全相同名称，避免同名保障项目被错误关联。
     */
    private String normalizeLegacyCoverageItemIds(CarInsuranceProduct product,
                                                   Map<String, CarInsuranceCoverageItem> coverageByCode,
                                                   Map<String, CarInsuranceCoverageItem> coverageByName,
                                                   Set<String> ambiguousCodes,
                                                   Set<String> ambiguousNames) {
        List<Map<String, Object>> config;
        try {
            config = readList(product.getCoverageConfigJson());
        } catch (ServiceException exception) {
            // 保持历史坏数据原样返回，避免一个旧方案阻断其他可用方案展示。
            return product.getCoverageConfigJson();
        }
        boolean changed = false;
        for (Map<String, Object> item : config) {
            if (item == null || toCoverageItemId(item.get("coverageItemId")) != null) {
                continue;
            }
            CarInsuranceCoverageItem matched = findLegacyCoverageItem(product, item, coverageByCode,
                coverageByName, ambiguousCodes, ambiguousNames);
            if (matched != null) {
                item.put("coverageItemId", matched.getId());
                changed = true;
            }
        }
        return changed ? write(config) : product.getCoverageConfigJson();
    }

    private CarInsuranceCoverageItem findLegacyCoverageItem(CarInsuranceProduct product, Map<String, Object> config,
                                                              Map<String, CarInsuranceCoverageItem> coverageByCode,
                                                              Map<String, CarInsuranceCoverageItem> coverageByName,
                                                              Set<String> ambiguousCodes,
                                                              Set<String> ambiguousNames) {
        String insuranceType = StringUtils.hasText(product.getInsuranceType())
            ? product.getInsuranceType() : stringValue(config.get("insuranceType"));
        CarInsuranceCoverageItem matched = findMatchingCoverageItem(coverageByCode, ambiguousCodes,
            stringValue(config.get("itemCode")), insuranceType);
        if (matched != null) {
            return matched;
        }
        return findMatchingCoverageItem(coverageByName, ambiguousNames, stringValue(config.get("itemName")),
            insuranceType);
    }

    private CarInsuranceCoverageItem findMatchingCoverageItem(Map<String, CarInsuranceCoverageItem> index,
                                                                Set<String> ambiguousKeys, String key,
                                                                String insuranceType) {
        if (!StringUtils.hasText(key) || ambiguousKeys.contains(key)) {
            return null;
        }
        CarInsuranceCoverageItem item = index.get(key);
        if (item == null || (StringUtils.hasText(insuranceType) && !insuranceType.equals(item.getInsuranceType()))) {
            return null;
        }
        return item;
    }

    private Long toCoverageItemId(Object value) {
        if (value == null) {
            return null;
        }
        try {
            long id = Long.parseLong(String.valueOf(value));
            return id > 0 ? id : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveProduct(InsuranceProductSaveDTO dto) {
        CarInsuranceProduct entity = dto.getId() == null ? new CarInsuranceProduct() : requireProduct(dto.getId());
        Long previousCost = entity.getDefaultCostCents();
        String config = resolveCoverageConfig(dto);
        String summary = StringUtils.hasText(dto.getCoverageContent()) ? dto.getCoverageContent().trim() : coverageSummary(config);
        if (!StringUtils.hasText(summary)) throw new ServiceException("请至少配置一个保障小项或填写保障内容摘要");
        BeanUtils.copyProperties(dto, entity, "id", "coverageItemIds", "coverageItems");
        entity.setInsurerName(dto.getInsurerName().trim());
        entity.setProductName(dto.getProductName().trim());
        entity.setCoverageContent(summary);
        entity.setCoverageConfigJson(config);
        entity.setStatus(StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : "enabled");
        // 新产品默认成本必须有确定值；编辑旧产品时省略该字段则保留原冻结规则，避免页面升级覆盖历史配置。
        entity.setDefaultCostCents(dto.getDefaultCostCents() == null
            ? (previousCost == null ? 0L : previousCost) : dto.getDefaultCostCents());
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) { entity.setCreateBy(SecurityUtils.getUsername()); productMapper.insert(entity); } else productMapper.updateById(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProductStatus(Long id, String status) {
        if (!"enabled".equals(status) && !"disabled".equals(status)) {
            throw new ServiceException("产品状态只能为enabled或disabled");
        }
        CarInsuranceProduct product = requireProduct(id);
        if (status.equals(product.getStatus())) {
            return;
        }
        product.setStatus(status);
        product.setUpdateBy(SecurityUtils.getUsername());
        productMapper.updateById(product);
    }

    @Override
    public void deleteProduct(Long id) {
        if (policyMapper.selectCount(new LambdaQueryWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getProductId, id)) > 0) throw new ServiceException("该保险产品已被保单引用，请停用后保留历史记录");
        if (productMapper.deleteById(id) == 0) throw new ServiceException("保险产品不存在");
    }

    @Override public IPage<InsuranceCoverageItemVO> listCoverageItems(Integer pageNum, Integer pageSize, String keyword, String status) {
        IPage<CarInsuranceCoverageItem> page = coverageItemMapper.selectPage(new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 10, 50)), new LambdaQueryWrapper<CarInsuranceCoverageItem>()
            .eq(StringUtils.hasText(status), CarInsuranceCoverageItem::getStatus, status)
            .and(StringUtils.hasText(keyword), q -> q.like(CarInsuranceCoverageItem::getItemName, keyword).or().like(CarInsuranceCoverageItem::getItemCode, keyword))
            .orderByAsc(CarInsuranceCoverageItem::getSortOrder));
        return page.convert(item -> BeanUtils.copyTo(item, new InsuranceCoverageItemVO()));
    }
    @Override public Long saveCoverageItem(InsuranceCoverageItemSaveDTO dto) {
        boolean creating = dto.getId() == null;
        CarInsuranceCoverageItem item = creating ? new CarInsuranceCoverageItem() : coverageItemMapper.selectById(dto.getId());
        if (item == null) throw new ServiceException("保险小项目不存在");
        // 编码和项目分类都是系统控制字段：前者不能被外部修改，后者必须由保险分类单向推导，
        // 从根源上防止 API 绕过页面提交“商业保险 + mandatory”等矛盾组合。
        BeanUtils.copyProperties(dto, item, "id", "itemCode", "itemCategory");
        item.setInsuranceType(dto.getInsuranceType().trim());
        item.setItemCategory(coverageCategoryFromInsuranceType(item.getInsuranceType()));
        item.setItemName(dto.getItemName().trim());
        item.setCoverageDescription(dto.getCoverageDescription().trim()); item.setStatus(StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : "enabled");
        item.setDefaultPremiumCents(dto.getDefaultPremiumCents() == null ? 0L : dto.getDefaultPremiumCents());
        if (creating) {
            item.setCreateBy(SecurityUtils.getUsername());
            insertCoverageItemWithGeneratedCode(item);
        } else coverageItemMapper.updateById(item);
        return item.getId();
    }
    @Override public void deleteCoverageItem(Long id) { if (coverageItemMapper.deleteById(id) == 0) throw new ServiceException("保险小项目不存在"); }

    @Override
    public IPage<InsurancePolicyVO> listPolicies(Integer pageNum, Integer pageSize, String keyword, String status, String orderNo, String expiryBefore) {
        Page<CarInsurancePolicy> page = new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 10, 50));
        LambdaQueryWrapper<CarInsurancePolicy> query = new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(StringUtils.hasText(status), CarInsurancePolicy::getStatus, status)
            .and(StringUtils.hasText(keyword), w -> w.like(CarInsurancePolicy::getPolicyNo, keyword).or().like(CarInsurancePolicy::getProductName, keyword));
        if (StringUtils.hasText(orderNo)) {
            // 保单表没有冗余订单号，先将精确订单号解析为订单主键，再限制保单查询，避免前端跳转后误操作其他订单的保单。
            List<Long> orderIds = orderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                    .select(CarOrder::getId)
                    .eq(CarOrder::getOrderNo, orderNo.trim()))
                .stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toList());
            if (orderIds.isEmpty()) {
                return new Page<>(page.getCurrent(), page.getSize(), 0);
            }
            query.in(CarInsurancePolicy::getOrderId, orderIds);
        }
        applyPolicyScope(query);
        if (StringUtils.hasText(expiryBefore)) query.le(CarInsurancePolicy::getExpiryDate, LocalDate.parse(expiryBefore));
        Page<CarInsurancePolicy> source = policyMapper.selectPage(page, query.orderByAsc(CarInsurancePolicy::getExpiryDate));
        Page<InsurancePolicyVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(item -> toVo(item, false)).collect(Collectors.toList()));
        return result;
    }

    @Override public InsurancePolicyVO getPolicy(Long id) { return toVo(requirePolicy(id), true); }

    @Override
    public List<InsurancePolicyOrderOptionVO> listPolicyOrderOptions() {
        LambdaQueryWrapper<CarOrder> query = new LambdaQueryWrapper<CarOrder>()
            .orderByDesc(CarOrder::getId);
        applyOrderScope(query);
        List<CarOrder> orders = orderMapper.selectList(query);
        if (orders == null || orders.isEmpty()) {
            return Collections.emptyList();
        }
        return orders.stream().map(this::toPolicyOrderOption).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPayment(Long policyId) {
        CarInsurancePolicy policy = requirePolicy(policyId);
        if (!POLICY_STATUS_EFFECTIVE.equals(policy.getStatus())) {
            throw new ServiceException("只有有效保单可以确认收款");
        }
        if (POLICY_KIND_INITIAL.equals(policy.getPolicyKind())) {
            throw new ServiceException("购车初保已包含在购车尾款中，无需单独确认收款");
        }
        if ("1".equals(policy.getPayStatus())) {
            return;
        }
        // 收款确认只标记真实到账，不改变保单状态；保单有效与资金到账是两个独立业务事实。
        // 使用支付状态 CAS，避免两个后台请求都认为自己完成了收款并各自写入一条支付事件。
        LocalDateTime paidTime = LocalDateTime.now();
        int changed = policyMapper.update(null, new UpdateWrapper<CarInsurancePolicy>()
            .eq("id", policyId)
            .eq("status", POLICY_STATUS_EFFECTIVE)
            .eq("pay_status", "0")
            .set("pay_status", "1")
            .set("paid_time", paidTime)
            .set("update_by", SecurityUtils.getUsername()));
        if (changed == 0) {
            // CAS 失败后必须重新读取事实。另一请求已成功时属于幂等重放；其他状态变化则拒绝伪造支付事件。
            CarInsurancePolicy current = policyMapper.selectById(policyId);
            if (current != null && POLICY_STATUS_EFFECTIVE.equals(current.getStatus())
                && "1".equals(current.getPayStatus())) {
                return;
            }
            throw new ServiceException("保单收款状态已变化，请刷新后重试");
        }
        outboxService.appendPaymentCompleted(PaymentBizType.INSURANCE_POLICY, policyId, null, null,
            policy.getPremiumCents() == null ? 0L : policy.getPremiumCents(), paidTime);
    }

    @Override
    public InsuranceDashboardVO dashboard() {
        List<CarInsurancePolicy> policies = listScopedPolicies();
        LocalDate today = LocalDate.now();
        LocalDate sevenDaysLater = today.plusDays(7);
        LocalDate sixtyDaysLater = today.plusDays(60);
        InsuranceDashboardVO result = new InsuranceDashboardVO();
        result.setPolicyCount(policies.size());
        long paidPremium = 0L;
        for (CarInsurancePolicy policy : policies) {
            if (!POLICY_STATUS_EFFECTIVE.equals(policy.getStatus())) {
                continue;
            }
            LocalDate expiryDate = policy.getExpiryDate();
            if (expiryDate != null && !expiryDate.isBefore(today) && !expiryDate.isAfter(sevenDaysLater)) {
                result.setExpiringWithin7DaysCount(result.getExpiringWithin7DaysCount() + 1);
            }
            if (expiryDate != null && !expiryDate.isBefore(today) && !expiryDate.isAfter(sixtyDaysLater)) {
                result.setExpiringWithin60DaysCount(result.getExpiringWithin60DaysCount() + 1);
            }
            if (!"1".equals(policy.getPayStatus())) {
                result.setPendingPaymentCount(result.getPendingPaymentCount() + 1);
                continue;
            }
            paidPremium += policy.getPremiumCents() == null ? 0L : policy.getPremiumCents();
        }
        result.setPaidPremiumCents(paidPremium);
        List<Long> policyIds = policies.stream().map(CarInsurancePolicy::getId).collect(Collectors.toList());
        if (!policyIds.isEmpty()) {
            result.setClaimCount(eventMapper.selectCount(new LambdaQueryWrapper<CarInsuranceEvent>()
                .eq(CarInsuranceEvent::getEventType, EVENT_CLAIM).in(CarInsuranceEvent::getPolicyId, policyIds)));
        }
        return result;
    }

    @Override
    public IPage<InsurancePolicyVO> listRenewalTasks(Integer pageNum, Integer pageSize, Integer days) {
        int validDays = days == null ? 60 : Math.max(1, Math.min(days, 180));
        LambdaQueryWrapper<CarInsurancePolicy> query = new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getStatus, POLICY_STATUS_EFFECTIVE)
            .isNotNull(CarInsurancePolicy::getExpiryDate)
            .between(CarInsurancePolicy::getExpiryDate, LocalDate.now(), LocalDate.now().plusDays(validDays));
        applyPolicyScope(query);
        Page<CarInsurancePolicy> source = policyMapper.selectPage(
            new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 10, 50)),
            query.orderByAsc(CarInsurancePolicy::getExpiryDate));
        Page<InsurancePolicyVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(item -> toVo(item, false)).collect(Collectors.toList()));
        return result;
    }

    @Override
    public IPage<InsuranceClaimVO> listClaims(Integer pageNum, Integer pageSize, String status) {
        List<Long> policyIds = listScopedPolicies().stream().map(CarInsurancePolicy::getId).collect(Collectors.toList());
        Page<CarInsuranceEvent> result = new Page<>(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize, 10, 50));
        if (policyIds.isEmpty()) {
            return new Page<>(result.getCurrent(), result.getSize(), 0);
        }
        return eventMapper.selectPage(result, new LambdaQueryWrapper<CarInsuranceEvent>()
            .eq(CarInsuranceEvent::getEventType, EVENT_CLAIM)
            .eq(StringUtils.hasText(status), CarInsuranceEvent::getEventStatus, status)
            .in(CarInsuranceEvent::getPolicyId, policyIds)
            .orderByDesc(CarInsuranceEvent::getEventDate)
            .orderByDesc(CarInsuranceEvent::getId))
            .convert(item -> BeanUtils.copyTo(item, new InsuranceClaimVO()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long savePolicy(InsurancePolicySaveDTO dto) {
        // productId 是保单与现有保险方案表的可选关联；不允许保存一个无法查询、无法追溯的方案 ID。
        CarInsuranceProduct product = dto.getProductId() == null ? null : requireProduct(dto.getProductId());
        boolean creating = dto.getId() == null;
        CarInsurancePolicy entity = creating ? new CarInsurancePolicy() : requirePolicy(dto.getId());
        CarOrder order;
        if (creating) {
            // 新建保单只能从当前人员可接入的订单发起；一旦建档，后续处理均按保单自身经办人归属。
            order = requireAccessibleOrder(dto.getOrderId());
            if (order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
                throw new ServiceException("已取消的购车订单不能新建保险保单");
            }
        } else if (!entity.getOrderId().equals(dto.getOrderId())) {
            throw new ServiceException("已建档保单不允许变更关联订单");
        } else {
            order = orderMapper.selectById(entity.getOrderId());
            if (order == null) {
                throw new ServiceException("保单关联购车订单不存在");
            }
        }
        String previousKind = normalizePolicyKind(entity.getPolicyKind(), false);
        String policyKind = StringUtils.hasText(dto.getPolicyKind())
            ? normalizePolicyKind(dto.getPolicyKind(), creating)
            : (creating ? POLICY_KIND_INITIAL : previousKind);
        if (!creating && !Objects.equals(previousKind, policyKind)) {
            throw new ServiceException("已建档保单不允许变更初保或续保类型");
        }
        validatePolicyRelation(entity, order, policyKind, dto.getRenewalOfPolicyId(), creating);
        String previousStatus = entity.getStatus();
        Long previousPremium = entity.getPremiumCents();
        Long previousCost = entity.getCostCents();
        String previousPayStatus = entity.getPayStatus();
        BeanUtils.copyProperties(dto, entity, "id", "policyKind", "renewalOfPolicyId", "businessKey",
            "premiumCents", "costCents", "paymentSource", "payStatus", "paidTime", "handlerSysUserId", "policyNo");
        String targetStatus = StringUtils.hasText(dto.getStatus())
            ? dto.getStatus()
            : (creating ? POLICY_STATUS_DRAFT : previousStatus);
        validatePolicyStatus(previousStatus, targetStatus, entity.getEffectiveDate(), entity.getExpiryDate());
        if (POLICY_STATUS_EFFECTIVE.equals(targetStatus) && POLICY_KIND_INITIAL.equals(policyKind)) {
            assertPurchaseWorkflowReady(order);
        }
        entity.setStatus(targetStatus);
        entity.setPolicyKind(policyKind);
        entity.setRenewalOfPolicyId(POLICY_KIND_RENEWAL.equals(policyKind) ? dto.getRenewalOfPolicyId() : null);
        entity.setInsurerName(normalizeOptionalText(dto.getInsurerName()));
        entity.setProductName(normalizeOptionalText(dto.getProductName()));
        entity.setInsuranceType(normalizeOptionalText(dto.getInsuranceType()));
        if (POLICY_KIND_INITIAL.equals(policyKind)) {
            applyInitialPremium(order.getId(), dto, entity, targetStatus);
        } else if (POLICY_KIND_RENEWAL.equals(policyKind)) {
            applyRenewalPremium(dto, entity, creating, previousPremium, previousPayStatus, targetStatus);
        } else if (dto.getPremiumCents() != null) {
            entity.setPremiumCents(dto.getPremiumCents());
        }
        if (!creating && POLICY_KIND_INITIAL.equals(policyKind)
            && ("1".equals(previousPayStatus) || POLICY_STATUS_EFFECTIVE.equals(previousStatus))
            && !Objects.equals(previousPremium, entity.getPremiumCents())) {
            throw new ServiceException("已生效或已收款的初保不允许修改保费");
        }
        applyPolicyCost(order, product, dto, entity, creating, previousStatus, previousCost, previousPayStatus);
        if (POLICY_STATUS_EFFECTIVE.equals(targetStatus)
            && (POLICY_KIND_INITIAL.equals(policyKind) || POLICY_KIND_RENEWAL.equals(policyKind))
            && entity.getCostCents() == null) {
            throw new ServiceException("保单生效前必须配置保险成本");
        }
        if (entity.getPremiumCents() != null && entity.getPremiumCents() < 0) {
            throw new ServiceException("保单实收保费不能小于0");
        }
        if (!POLICY_STATUS_DRAFT.equals(targetStatus)) {
            validatePolicyRequiredFields(entity);
        }
        if (!POLICY_STATUS_DRAFT.equals(targetStatus) && entity.getPremiumCents() == null) {
            throw new ServiceException("保单实收保费不能为空且不能小于0");
        }
        entity.setPaymentSource(POLICY_KIND_INITIAL.equals(policyKind)
            ? PAYMENT_SOURCE_CAR_FINAL : PAYMENT_SOURCE_INSURANCE);
        if (entity.getPayStatus() == null) {
            entity.setPayStatus("0");
        }
        // 初保收款事实来自购车尾款；保单生效和尾款支付先后不影响最终佣金入账。
        if (POLICY_KIND_INITIAL.equals(policyKind) && order.getFinalPaymentPaidTime() != null) {
            entity.setPayStatus("1");
            entity.setPaidTime(order.getFinalPaymentPaidTime());
        }
        if (creating) {
            entity.setBusinessKey(buildBusinessKey(policyKind, order.getId()));
        } else if (!StringUtils.hasText(entity.getBusinessKey())) {
            entity.setBusinessKey(buildBusinessKey(policyKind, order.getId()));
        }
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (creating) {
            entity.setPolicyNo(generatePolicyNo());
            entity.setHandlerSysUserId(SecurityUtils.getUserId());
            entity.setCreateBy(SecurityUtils.getUsername());
            policyMapper.insert(entity);
            // 归属快照买方必须是真实车主（customerUserId），禁止回退到代客下单的销售员 userId，
            // 否则会沿销售员自己的上级链解析门店/业务员/分销商，导致佣金发到错误的人头上且无法纠正。
            capturePolicyAttribution(entity, order);
        } else {
            policyMapper.updateById(entity);
        }
        // 合同签署 Outbox 与保险部建档可能紧邻发生，先幂等物化部门任务，再把保险任务推进到处理中。
        // 保单生效事件最终将该任务置为 completed，避免保险部只能看到孤立保单或任务永远停在 pending。
        if (POLICY_KIND_INITIAL.equals(policyKind)) {
            orderDepartmentTaskService.ensurePurchaseTasks(entity.getOrderId());
            orderDepartmentTaskService.markProcessing(entity.getOrderId(), "insurance", "issue_policy");
        }
        if (POLICY_STATUS_EFFECTIVE.equals(entity.getStatus())) {
            outboxService.append(
                "insurance_policy", entity.getId(), "INSURANCE_POLICY_EFFECTIVE",
                "INSURANCE_POLICY_EFFECTIVE:" + entity.getId(),
                Map.of("policyId", entity.getId(), "orderId", entity.getOrderId(),
                    "premiumCents", entity.getPremiumCents() == null ? 0L : entity.getPremiumCents())
            );
        }
        syncExpiry(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long ensureInitialDraftForOrder(Long orderId) {
        if (orderId == null) {
            throw new ServiceException("购车订单ID不能为空");
        }
        CarOrder order = requireAccessibleOrder(orderId);
        if (order.getCancelledTime() != null || CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("已取消的购车订单不能新建保险保单");
        }

        CarInsurancePolicy existing = findInitialPolicy(orderId);
        if (existing != null) {
            return existing.getId();
        }

        CarOrderInfo orderInfo = orderInfoMapper.selectById(orderId);
        InsurancePolicyOrderOptionVO snapshot = new InsurancePolicyOrderOptionVO();
        snapshot.setOrderId(orderId);
        if (orderInfo != null) {
            applyOrderInsuranceSnapshot(snapshot, orderInfo);
        }

        CarInsuranceProduct product = snapshot.getProductId() == null
            ? null : productMapper.selectById(snapshot.getProductId());
        CarInsurancePolicy draft = new CarInsurancePolicy();
        draft.setOrderId(orderId);
        draft.setPolicyKind(POLICY_KIND_INITIAL);
        draft.setBusinessKey(buildBusinessKey(POLICY_KIND_INITIAL, orderId));
        draft.setProductId(snapshot.getProductId());
        draft.setInsurerName(snapshot.getInsurerName());
        draft.setProductName(snapshot.getProductName());
        draft.setInsuranceType(snapshot.getInsuranceType());
        draft.setStatus(POLICY_STATUS_DRAFT);
        Long premium = orderInfo == null ? null : orderInfo.getConfirmedInsuranceCents();
        if (premium == null && orderInfo != null) {
            premium = orderInfo.getQuotedInsuranceCents();
        }
        if (premium != null && premium < 0) {
            throw new ServiceException("订单保险报价异常，请先核对订单费用");
        }
        draft.setPremiumCents(premium);
        Long cost = product == null ? null : product.getDefaultCostCents();
        if (cost == null && orderInfo != null) {
            cost = orderInfo.getInsuranceCostCents();
        }
        draft.setCostCents(cost);
        draft.setPolicyNo(generatePolicyNo());
        draft.setPaymentSource(PAYMENT_SOURCE_CAR_FINAL);
        draft.setPayStatus(order.getFinalPaymentPaidTime() == null ? "0" : "1");
        draft.setPaidTime(order.getFinalPaymentPaidTime());
        draft.setHandlerSysUserId(SecurityUtils.getUserId());
        draft.setCreateBy(SecurityUtils.getUsername());
        draft.setUpdateBy(SecurityUtils.getUsername());

        try {
            if (policyMapper.insert(draft) != 1) {
                throw new ServiceException("创建保险草稿失败");
            }
        } catch (DuplicateKeyException exception) {
            // 唯一业务键命中时，另一请求已创建该订单初保；返回同一记录以保证幂等。
            CarInsurancePolicy concurrent = findInitialPolicy(orderId);
            if (concurrent == null) {
                throw exception;
            }
            return concurrent.getId();
        }

        capturePolicyAttribution(draft, order);
        orderDepartmentTaskService.ensurePurchaseTasks(orderId);
        orderDepartmentTaskService.markProcessing(orderId, "insurance", "issue_policy");
        syncExpiry(draft);
        return draft.getId();
    }

    private CarInsurancePolicy findInitialPolicy(Long orderId) {
        return policyMapper.selectOne(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .and(query -> query.eq(CarInsurancePolicy::getPolicyKind, POLICY_KIND_INITIAL)
                .or().isNull(CarInsurancePolicy::getPolicyKind))
            .orderByAsc(CarInsurancePolicy::getId)
            .last("LIMIT 1"));
    }

    private void capturePolicyAttribution(CarInsurancePolicy policy, CarOrder order) {
        Long buyerUserId = order.getCustomerUserId();
        if (buyerUserId == null) {
            throw new ServiceException("保单归属缺少客户主体，请先在订单中补全购车客户后再出单");
        }
        attributionSnapshotService.capture(
            "insurance", "insurance_policy_commission", policy.getId(), policy.getPolicyNo(),
            buyerUserId, order.getStoreId(), null
        );
    }

    private String normalizeOptionalText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private void validatePolicyRequiredFields(CarInsurancePolicy policy) {
        if (!StringUtils.hasText(policy.getInsurerName())) {
            throw new ServiceException("保险公司不能为空");
        }
        if (!StringUtils.hasText(policy.getProductName())) {
            throw new ServiceException("产品名称不能为空");
        }
        if (!StringUtils.hasText(policy.getInsuranceType())) {
            throw new ServiceException("保险类型不能为空");
        }
    }

    /**
     * 正常购车订单在下单时已经固化保险报价，初保只能沿用该金额，不能再接受页面传值覆盖。
     * 已确认落地费用优先于下单报价；只有早期没有报价快照的历史订单才继续走手工金额或新车计算器。
     */
    private void applyInitialPremium(Long orderId, InsurancePolicySaveDTO dto, CarInsurancePolicy policy,
                                     String targetStatus) {
        CarOrderInfo orderInfo = orderInfoMapper.selectById(orderId);
        Long orderPremium = orderInfo == null ? null : orderInfo.getConfirmedInsuranceCents();
        if (orderPremium == null && orderInfo != null) {
            orderPremium = orderInfo.getQuotedInsuranceCents();
        }
        if (orderPremium != null) {
            if (orderPremium < 0) {
                throw new ServiceException("订单保险报价异常，请先核对订单费用");
            }
            policy.setPremiumCents(orderPremium);
            return;
        }
        if (dto.getPremiumCents() != null) {
            policy.setPremiumCents(dto.getPremiumCents());
            return;
        }
        if (POLICY_STATUS_DRAFT.equals(targetStatus) && dto.getNewCarCalculation() == null) {
            return;
        }
        applyNewCarCalculation(dto.getNewCarCalculation(), policy);
    }

    private void applyRenewalPremium(InsurancePolicySaveDTO dto, CarInsurancePolicy policy, boolean creating,
                                     Long previousPremium, String previousPayStatus, String targetStatus) {
        if (!creating && ("1".equals(previousPayStatus) || POLICY_STATUS_EFFECTIVE.equals(policy.getStatus()))
            && dto.getPremiumCents() != null && !Objects.equals(previousPremium, dto.getPremiumCents())) {
            throw new ServiceException("已生效或已收款的续保单不允许修改保费");
        }
        if (dto.getPremiumCents() != null) {
            policy.setPremiumCents(dto.getPremiumCents());
        }
        if (POLICY_STATUS_DRAFT.equals(targetStatus)) {
            return;
        }
        if (policy.getPremiumCents() == null || policy.getPremiumCents() <= 0) {
            throw new ServiceException("续保保单保费必须大于0");
        }
    }

    private void applyPolicyCost(CarOrder order, CarInsuranceProduct product, InsurancePolicySaveDTO dto,
                                 CarInsurancePolicy policy, boolean creating, String previousStatus,
                                 Long previousCost, String previousPayStatus) {
        if (!creating && ("1".equals(previousPayStatus) || POLICY_STATUS_EFFECTIVE.equals(policy.getStatus()))
            && dto.getCostCents() != null && !Objects.equals(previousCost, dto.getCostCents())) {
            throw new ServiceException("已生效或已收款的保单不允许修改保险成本");
        }
        if (!creating) {
            Long cost = dto.getCostCents() == null ? previousCost : dto.getCostCents();
            // 草稿进入生效前若客户端未显式带成本，服务端仍按产品默认值/旧订单成本快照补齐，
            // 避免产品已配置成本却因编辑页面漏传而无法冻结保单利润口径。
            if (cost == null && POLICY_STATUS_DRAFT.equals(previousStatus)
                && (POLICY_KIND_INITIAL.equals(policy.getPolicyKind()) || POLICY_KIND_RENEWAL.equals(policy.getPolicyKind()))) {
                cost = product == null ? null : product.getDefaultCostCents();
                if (cost == null && POLICY_KIND_INITIAL.equals(policy.getPolicyKind())) {
                    CarOrderInfo info = orderInfoMapper.selectById(order.getId());
                    cost = info == null ? null : info.getInsuranceCostCents();
                }
            }
            policy.setCostCents(cost);
            return;
        }
        Long cost = dto.getCostCents();
        if (cost == null && product != null) {
            cost = product.getDefaultCostCents();
        }
        // 旧订单只有成本快照而没有产品目录默认值时，保留该历史快照作为兼容补录口径。
        if (cost == null && POLICY_KIND_INITIAL.equals(policy.getPolicyKind())) {
            CarOrderInfo info = orderInfoMapper.selectById(order.getId());
            cost = info == null ? null : info.getInsuranceCostCents();
        }
        policy.setCostCents(cost);
    }

    private void validatePolicyRelation(CarInsurancePolicy entity, CarOrder order, String policyKind,
                                        Long renewalOfPolicyId, boolean creating) {
        if (POLICY_KIND_INITIAL.equals(policyKind)) {
            if (renewalOfPolicyId != null) {
                throw new ServiceException("初保不能关联续保来源保单");
            }
            if (creating && policyMapper.selectCount(new LambdaQueryWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getOrderId, order.getId())
                .and(q -> q.eq(CarInsurancePolicy::getPolicyKind, POLICY_KIND_INITIAL)
                    .or().isNull(CarInsurancePolicy::getPolicyKind))) > 0) {
                throw new ServiceException("该购车订单已经存在初保保单，不能重复出单");
            }
            return;
        }
        if (POLICY_KIND_RENEWAL.equals(policyKind)) {
            if (renewalOfPolicyId == null || renewalOfPolicyId.equals(entity.getId())) {
                throw new ServiceException("续保必须关联上一张保单");
            }
            CarInsurancePolicy source = policyMapper.selectById(renewalOfPolicyId);
            if (source == null || !Objects.equals(source.getOrderId(), order.getId())
                || POLICY_STATUS_CANCELLED.equals(source.getStatus())
                || !(POLICY_STATUS_EFFECTIVE.equals(source.getStatus()) || POLICY_STATUS_EXPIRED.equals(source.getStatus()))) {
                throw new ServiceException("续保来源保单不存在、已作废或不属于同一购车客户");
            }
            return;
        }
        if (!POLICY_KIND_LEGACY.equals(policyKind)) {
            throw new ServiceException("保险业务类型不合法");
        }
    }

    private String normalizePolicyKind(String value, boolean creating) {
        if (StringUtils.hasText(value)) {
            if (POLICY_KIND_INITIAL.equals(value) || POLICY_KIND_RENEWAL.equals(value)
                || POLICY_KIND_LEGACY.equals(value)) {
                return value;
            }
            throw new ServiceException("保险业务类型不合法");
        }
        return creating ? POLICY_KIND_INITIAL : POLICY_KIND_LEGACY;
    }

    private String buildBusinessKey(String policyKind, Long orderId) {
        if (POLICY_KIND_INITIAL.equals(policyKind)) {
            return "initial:" + orderId;
        }
        return policyKind + ":" + UUID.randomUUID().toString().replace("-", "");
    }

    @Override public void addMaterial(InsuranceMaterialSaveDTO dto) {
        CarInsurancePolicy policy = requirePolicy(dto.getPolicyId());
        String policyMaterialPrefix = "insurance/material/" + policy.getId() + "/";
        if (!dto.getObjectKey().startsWith(policyMaterialPrefix)) throw new ServiceException("资料必须通过对应保单的上传入口上传");
        List<Map<String, Object>> materials = readList(policy.getMaterialJson());
        materials.add(Map.of("type", dto.getMaterialType(), "fileName", dto.getFileName(), "objectKey", dto.getObjectKey()));
        policy.setMaterialJson(write(materials)); policyMapper.updateById(policy);
    }

    @Override public void addFollowup(InsuranceFollowupSaveDTO dto) {
        Map<String, Object> extra = new LinkedHashMap<>();
        if (dto.getNextFollowupDate() != null) {
            extra.put("nextFollowupDate", dto.getNextFollowupDate());
        }
        addEvent(dto.getPolicyId(), EVENT_RENEWAL, dto.getFollowupDate(), dto.getFollowupStatus(),
            dto.getFollowupContent(), extra.isEmpty() ? null : extra);
    }

    @Override public void addClaim(InsuranceClaimSaveDTO dto) {
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("claimNo", dto.getClaimNo());
        if (dto.getClaimAmountCents() != null) {
            extra.put("claimAmountCents", dto.getClaimAmountCents());
        }
        addEvent(dto.getPolicyId(), EVENT_CLAIM, dto.getAccidentDate(), dto.getStatus(), dto.getDescription(), extra);
    }

    @Override
    public void updateClaim(Long id, InsuranceClaimSaveDTO dto) {
        CarInsuranceEvent event = eventMapper.selectById(id);
        if (event == null || !EVENT_CLAIM.equals(event.getEventType())) {
            throw new ServiceException("理赔案件不存在");
        }
        // 理赔事件只保存保单主键。先按事件原始保单校验数据权限，并拒绝前端传入的跨保单更新请求。
        requirePolicy(event.getPolicyId());
        if (!event.getPolicyId().equals(dto.getPolicyId())) {
            throw new ServiceException("理赔案件不允许变更所属保单");
        }
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("claimNo", dto.getClaimNo());
        if (dto.getClaimAmountCents() != null) {
            extra.put("claimAmountCents", dto.getClaimAmountCents());
        }
        event.setEventDate(dto.getAccidentDate());
        event.setEventStatus(dto.getStatus());
        event.setEventContent(dto.getDescription().trim());
        event.setExtraJson(write(extra));
        event.setUpdateBy(SecurityUtils.getUsername());
        eventMapper.updateById(event);
    }

    private void addEvent(Long policyId, String type, LocalDate date, String status, String content, Map<String, Object> extra) {
        requirePolicy(policyId); CarInsuranceEvent event = new CarInsuranceEvent();
        event.setPolicyId(policyId); event.setEventType(type); event.setEventDate(date == null ? LocalDate.now() : date); event.setEventStatus(status); event.setEventContent(content.trim());
        event.setExtraJson(extra == null ? null : write(extra)); event.setHandlerSysUserId(SecurityUtils.getUserId()); event.setCreateBy(SecurityUtils.getUsername()); eventMapper.insert(event);
    }

    private InsurancePolicyVO toVo(CarInsurancePolicy policy, boolean details) {
        InsurancePolicyVO vo = new InsurancePolicyVO(); BeanUtils.copyProperties(policy, vo);
        CarOrder order = policy.getOrderId() == null ? null : orderMapper.selectById(policy.getOrderId());
        if (order != null) {
            vo.setOrderNo(order.getOrderNo());
            Long customerId = order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId();
            DistUser customer = customerId == null ? null : distUserService.getById(customerId);
            if (customer != null) {
                vo.setCustomerName(StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername());
            }
            CarOrderInfo orderInfo = orderInfoMapper.selectById(order.getId());
            if (orderInfo != null && orderInfo.getVariantId() != null) {
                CarVariant variant = variantMapper.selectById(orderInfo.getVariantId());
                if (variant != null) {
                    CarModel model = variant.getModelId() == null ? null : modelMapper.selectById(variant.getModelId());
                    String modelName = model == null ? "" : model.getName();
                    vo.setVariantName(StringUtils.hasText(modelName) && StringUtils.hasText(variant.getName())
                        ? modelName + " / " + variant.getName()
                        : (StringUtils.hasText(modelName) ? modelName : variant.getName()));
                }
            }
        }
        if (details) {
            List<InsuranceMaterialVO> materials = new ArrayList<>();
            for (Map<String, Object> item : readList(policy.getMaterialJson())) {
                InsuranceMaterialVO material = new InsuranceMaterialVO();
                material.setMaterialType(String.valueOf(item.get("type")));
                material.setFileName(String.valueOf(item.get("fileName")));
                material.setObjectKey(String.valueOf(item.get("objectKey")));
                materials.add(material);
            }
            vo.setMaterials(materials);
            vo.setEvents(eventMapper.selectList(new LambdaQueryWrapper<CarInsuranceEvent>()
                .eq(CarInsuranceEvent::getPolicyId, policy.getId())
                .orderByDesc(CarInsuranceEvent::getEventDate)
                .orderByDesc(CarInsuranceEvent::getId)));
        }
        return vo;
    }

    private InsurancePolicyOrderOptionVO toPolicyOrderOption(CarOrder order) {
        InsurancePolicyOrderOptionVO option = new InsurancePolicyOrderOptionVO();
        option.setOrderId(order.getId());
        option.setOrderNo(order.getOrderNo());
        Long customerId = order.getCustomerUserId() == null ? order.getUserId() : order.getCustomerUserId();
        DistUser customer = customerId == null ? null : distUserService.getById(customerId);
        if (customer != null) {
            option.setCustomerName(StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername());
        }
        CarOrderInfo orderInfo = orderInfoMapper.selectById(order.getId());
        if (orderInfo != null) {
            applyOrderInsuranceSnapshot(option, orderInfo);
        }
        if (orderInfo != null && orderInfo.getVariantId() != null) {
            CarVariant variant = variantMapper.selectById(orderInfo.getVariantId());
            if (variant != null) {
                CarModel model = variant.getModelId() == null ? null : modelMapper.selectById(variant.getModelId());
                String modelName = model == null ? "" : model.getName();
                option.setVariantName(StringUtils.hasText(modelName) && StringUtils.hasText(variant.getName())
                    ? modelName + " / " + variant.getName()
                    : (StringUtils.hasText(modelName) ? modelName : variant.getName()));
            }
        }
        return option;
    }

    /**
     * 订单保存的是客户确认下单当时的保险快照。这里仅做字段拆解，不回查当前产品配置，也不重新计价，
     * 避免产品改名、调价后历史订单在出单环节被静默替换为新口径。
     */
    private void applyOrderInsuranceSnapshot(InsurancePolicyOrderOptionVO option, CarOrderInfo orderInfo) {
        option.setPremiumCents(orderInfo.getQuotedInsuranceCents());
        if (!StringUtils.hasText(orderInfo.getInsurancePlanSnapshotJson())) {
            return;
        }
        try {
            JsonNode product = objectMapper.readTree(orderInfo.getInsurancePlanSnapshotJson()).path("insuranceProduct");
            if (!product.isObject()) {
                return;
            }
            option.setProductId(product.path("id").canConvertToLong() ? product.path("id").longValue() : null);
            option.setInsurerName(jsonText(product, "insurerName"));
            option.setProductName(jsonText(product, "productName"));
            option.setInsuranceType(jsonText(product, "insuranceType"));
        } catch (Exception ignored) {
            // 旧订单可能存在人工写入或历史格式的坏快照。订单仍应出现在选择列表中，
            // 只是不自动回填产品字段，由保险专员通过产品下拉框补选。
        }
    }

    private String jsonText(JsonNode node, String fieldName) {
        String value = node.path(fieldName).asText(null);
        return StringUtils.hasText(value) ? value : null;
    }

    /** 保单号由服务端生成，避免人工重复、改号以及前端伪造历史保单号。 */
    private String generatePolicyNo() {
        return "BD" + POLICY_NO_TIME_FORMATTER.format(LocalDateTime.now())
            + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    /**
     * 新增保障项目的内部编码。时间戳便于排查，UUID 随机段避免同毫秒并发创建时冲突；
     * 总长度为 26，满足 item_code VARCHAR(32) 的约束。
     */
    private String generateCoverageItemCode() {
        return "INS" + POLICY_NO_TIME_FORMATTER.format(LocalDateTime.now())
            + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private String coverageCategoryFromInsuranceType(String insuranceType) {
        return switch (insuranceType) {
            case "交强险" -> "mandatory";
            case "商业保险" -> "commercial";
            case "附加险" -> "additional";
            default -> throw new ServiceException("保险分类不合法");
        };
    }

    /**
     * 数据库唯一索引是编码最终一致性的保障。随机段极低概率碰撞时立即生成新编码重试，
     * 不把数据库重复键异常直接暴露给业务人员。
     */
    private void insertCoverageItemWithGeneratedCode(CarInsuranceCoverageItem item) {
        for (int attempt = 1; attempt <= COVERAGE_ITEM_CODE_MAX_RETRIES; attempt++) {
            item.setItemCode(generateCoverageItemCode());
            try {
                if (coverageItemMapper.insert(item) != 1) {
                    throw new ServiceException("保存保险保障项目失败");
                }
                return;
            } catch (DuplicateKeyException exception) {
                item.setId(null);
                if (attempt == COVERAGE_ITEM_CODE_MAX_RETRIES) {
                    throw new ServiceException("生成保障项目编码失败，请稍后重试");
                }
            }
        }
    }

    /**
     * 将新车计算器选择和计算结果写入现有保单的保障快照字段。
     *
     * <p>数据库没有独立报价表，coverage_snapshot_json 就是该保单的保险选择快照。前端不传各项保费和总保费，
     * 服务端根据支持类统一计算后覆盖 premium_cents，保证门店、小程序与后台保存的是同一套计算口径。</p>
     */
    private void applyNewCarCalculation(NewCarInsuranceCalculationDTO calculator, CarInsurancePolicy policy) {
        if (calculator == null) {
            if (policy.getPremiumCents() == null) {
                throw new ServiceException("手工录入保单时实收保费不能为空");
            }
            return;
        }

        NewCarInsuranceCalculatorSupport.VehicleType vehicleType = parseEnum(
            calculator.getVehicleType(), NewCarInsuranceCalculatorSupport.VehicleType.class, "车辆类型");
        NewCarInsuranceCalculatorSupport.ThirdPartyCoverage thirdPartyCoverage = parseEnum(
            calculator.getThirdPartyCoverage(), NewCarInsuranceCalculatorSupport.ThirdPartyCoverage.class, "三者险保额档位");
        NewCarInsuranceCalculatorSupport.SeatCoverage seatCoverage = parseEnum(
            calculator.getSeatCoverage(), NewCarInsuranceCalculatorSupport.SeatCoverage.class, "座位险额度档位");
        Set<NewCarInsuranceCalculatorSupport.AdditionalCoverage> additionalCoverages = parseAdditionalCoverages(calculator.getAdditionalCoverages());

        // 数据库金额以分存储；计算支持类以元为口径。小数点精确移动避免除法或 double 转换造成金额精度偏差。
        NewCarInsuranceCalculatorSupport.CalculationResult calculation = NewCarInsuranceCalculatorSupport.calculate(
            BigDecimal.valueOf(calculator.getVehiclePriceCents(), 2), vehicleType, thirdPartyCoverage, seatCoverage, additionalCoverages);
        List<String> additionalCoverageCodes = additionalCoverages.stream()
            .map(item -> item.name().toLowerCase(Locale.ROOT)).collect(Collectors.toList());
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("calculationVersion", NEW_CAR_CALCULATION_VERSION);
        snapshot.put("vehiclePriceCents", calculator.getVehiclePriceCents());
        snapshot.put("vehicleType", calculator.getVehicleType());
        snapshot.put("thirdPartyCoverage", calculator.getThirdPartyCoverage());
        snapshot.put("seatCoverage", calculator.getSeatCoverage());
        snapshot.put("additionalCoverages", additionalCoverageCodes);
        snapshot.put("compulsoryInsurancePremiumCents", toCents(calculation.compulsoryInsurancePremium()));
        snapshot.put("thirdPartyPremiumCents", toCents(calculation.thirdPartyPremium()));
        snapshot.put("damagePremiumCents", toCents(calculation.damagePremium()));
        snapshot.put("seatPremiumCents", toCents(calculation.seatPremium()));
        snapshot.put("additionalPremiumCents", toCents(calculation.additionalPremium()));
        snapshot.put("totalPremiumCents", toCents(calculation.totalPremium()));
        policy.setCoverageSnapshotJson(write(snapshot));
        policy.setPremiumCents(toCents(calculation.totalPremium()));
    }

    private Set<NewCarInsuranceCalculatorSupport.AdditionalCoverage> parseAdditionalCoverages(List<String> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptySet();
        }
        Set<NewCarInsuranceCalculatorSupport.AdditionalCoverage> result = EnumSet.noneOf(NewCarInsuranceCalculatorSupport.AdditionalCoverage.class);
        for (String value : values) {
            result.add(parseEnum(value, NewCarInsuranceCalculatorSupport.AdditionalCoverage.class, "附加险"));
        }
        return result;
    }

    private <E extends Enum<E>> E parseEnum(String value, Class<E> enumType, String fieldName) {
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            // DTO 校验是接口第一道防线；这里保留校验，确保服务层被其他内部调用时也不会接受未知档位。
            throw new ServiceException(fieldName + "不正确");
        }
    }

    private Long toCents(BigDecimal yuan) {
        return yuan.setScale(2, java.math.RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }

    /**
     * 将方案选择的保障项解析为 JSON 快照，而不依赖不存在的产品保障关联表。
     *
     * <p>新提交的数据必须携带 coverageItems 或 coverageItemIds，由服务端查询保障项主数据后写入
     * coverageConfigJson。保留仅提交原始 JSON 的分支，是为了可编辑历史方案；历史 JSON 不会被静默重写。</p>
     */
    private String resolveCoverageConfig(InsuranceProductSaveDTO dto) {
        boolean hasCoverageItems = dto.getCoverageItems() != null && !dto.getCoverageItems().isEmpty();
        boolean hasCoverageItemIds = dto.getCoverageItemIds() != null && !dto.getCoverageItemIds().isEmpty();
        boolean hasRawConfig = StringUtils.hasText(dto.getCoverageConfigJson());
        if ((hasCoverageItems && hasCoverageItemIds) || ((hasCoverageItems || hasCoverageItemIds) && hasRawConfig)) {
            throw new ServiceException("保障项配置只能在coverageItems、coverageItemIds或coverageConfigJson中选择一种提交方式");
        }
        if (!hasCoverageItems && !hasCoverageItemIds) {
            return normalizeCoverageConfig(dto.getCoverageConfigJson());
        }

        List<Long> coverageItemIds = hasCoverageItems
            ? dto.getCoverageItems().stream().map(item -> item.getCoverageItemId()).collect(Collectors.toList())
            : dto.getCoverageItemIds();
        Set<Long> selectedIds = new HashSet<>();
        for (Long coverageItemId : coverageItemIds) {
            validateCoverageItemId(coverageItemId, selectedIds);
        }
        // 一个方案通常会配置多个保障项。先完整校验请求编号再使用 IN 一次性读取主数据，
        // 避免按保障项逐条查库；后续仍按请求顺序生成快照，页面展示顺序保持不变。
        Map<Long, CarInsuranceCoverageItem> coverageItemsById = loadCoverageItems(selectedIds);
        List<Map<String, Object>> config = new ArrayList<>();
        if (hasCoverageItems) {
            for (var selected : dto.getCoverageItems()) {
                CarInsuranceCoverageItem item = requireEnabledCoverageItem(selected.getCoverageItemId(), coverageItemsById,
                    dto.getInsuranceType());
                config.add(buildCoverageConfigItem(item, selected.getPremiumCents(), selected.getBasicDefault()));
            }
        } else {
            for (Long coverageItemId : dto.getCoverageItemIds()) {
                CarInsuranceCoverageItem item = requireEnabledCoverageItem(coverageItemId, coverageItemsById,
                    dto.getInsuranceType());
                config.add(buildCoverageConfigItem(item, item.getDefaultPremiumCents(), Boolean.FALSE));
            }
        }
        return write(config);
    }

    private void validateCoverageItemId(Long coverageItemId, Set<Long> selectedIds) {
        if (coverageItemId == null || !selectedIds.add(coverageItemId)) {
            throw new ServiceException("保障项不能为空且不能重复选择");
        }
    }

    /**
     * 批量读取本次方案引用的保障项主数据。
     *
     * <p>主数据在保存时重新读取，不能信任前端提交的名称、状态或险种；未查询到的编号仍由后续统一校验处理，
     * 以维持原有“保障项不存在或已停用”提示。</p>
     */
    private Map<Long, CarInsuranceCoverageItem> loadCoverageItems(Set<Long> coverageItemIds) {
        if (coverageItemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return coverageItemMapper.selectList(new LambdaQueryWrapper<CarInsuranceCoverageItem>()
                .in(CarInsuranceCoverageItem::getId, coverageItemIds))
            .stream()
            .filter(Objects::nonNull)
            .filter(item -> item.getId() != null)
            .collect(Collectors.toMap(CarInsuranceCoverageItem::getId, item -> item, (left, right) -> left));
    }

    private CarInsuranceCoverageItem requireEnabledCoverageItem(Long coverageItemId,
                                                                 Map<Long, CarInsuranceCoverageItem> coverageItemsById,
                                                                 String productInsuranceType) {
        CarInsuranceCoverageItem item = coverageItemsById.get(coverageItemId);
        if (item == null || !"enabled".equals(item.getStatus())) {
            throw new ServiceException("保障项不存在或已停用");
        }
        if (!productInsuranceType.equals(item.getInsuranceType())) {
            throw new ServiceException("保障项适用险种与保险方案不一致");
        }
        return item;
    }

    private Map<String, Object> buildCoverageConfigItem(CarInsuranceCoverageItem item, Long premiumCents,
                                                        Boolean basicDefault) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("coverageItemId", item.getId());
        config.put("itemCode", item.getItemCode());
        config.put("itemName", item.getItemName());
        config.put("insuranceType", item.getInsuranceType());
        config.put("itemCategory", item.getItemCategory());
        config.put("description", item.getCoverageDescription());
        config.put("premiumCents", premiumCents == null ? item.getDefaultPremiumCents() : premiumCents);
        config.put("basicDefault", Boolean.TRUE.equals(basicDefault));
        return config;
    }

    private void validatePolicyStatus(String previousStatus, String targetStatus, LocalDate effectiveDate,
                                      LocalDate expiryDate) {
        // 草稿允许先保存订单关联并逐步补资料；进入有效、到期或取消等非草稿状态仍需完整期限。
        if (!POLICY_STATUS_DRAFT.equals(targetStatus) && (effectiveDate == null || expiryDate == null)) {
            throw new ServiceException("保单必须填写生效日期和到期日期");
        }
        if (effectiveDate != null && expiryDate != null && !expiryDate.isAfter(effectiveDate)) {
            throw new ServiceException("保单到期日期必须晚于生效日期");
        }
        if (!StringUtils.hasText(previousStatus) || previousStatus.equals(targetStatus)) {
            return;
        }
        if (POLICY_STATUS_CANCELLED.equals(previousStatus) || POLICY_STATUS_EXPIRED.equals(previousStatus)) {
            throw new ServiceException("已作废或已到期的保单不允许变更状态");
        }
        if (POLICY_STATUS_DRAFT.equals(previousStatus) && POLICY_STATUS_EXPIRED.equals(targetStatus)) {
            throw new ServiceException("草稿保单必须先进入生效状态后才能标记为到期");
        }
    }

    private String normalizeCoverageConfig(String json) { if (!StringUtils.hasText(json)) return "[]"; try { return write(objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {})); } catch (Exception e) { throw new ServiceException("保障小项配置格式不正确"); } }
    private String coverageSummary(String json) { return readList(json).stream().map(item -> String.valueOf(item.getOrDefault("itemName", ""))).filter(StringUtils::hasText).collect(Collectors.joining("、")); }
    private List<Map<String, Object>> readList(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception exception) {
            // Returning an empty list here would make the next edit overwrite corrupted historical material data.
            throw new ServiceException("保险JSON数据格式异常，请修复原始数据后重试");
        }
    }

    private void assertPurchaseWorkflowReady(CarOrder order) {
        if (!com.ruoyi.server.enums.PaymentType.FREE_CAR.equals(order.getPaymentType())
            && order.getDepositPaidTime() == null) {
            throw new ServiceException("购车定金支付成功后才能使新车保单生效");
        }
        if (order.getContractSignedTime() == null) {
            throw new ServiceException("购车合同生效后才能使新车保单生效");
        }
    }

    private String write(Object value) { try { return objectMapper.writeValueAsString(value); } catch (Exception e) { throw new ServiceException("保险数据序列化失败"); } }
    /**
     * 将订单摘要中的保险到期日重算为当前有效保单里最早到期的一张。
     *
     * <p>订单可能同时存在交强险和商业险，且保单状态可以从有效变成到期或取消；直接用最近一次编辑的
     * 保单覆盖摘要会留下旧日期，或掩盖更早到期的保障。工作台和运营预警仍读取摘要字段，因此每次保存
     * 保单后都基于有效保单重算；没有有效保单时清空摘要。</p>
     */
    private void syncExpiry(CarInsurancePolicy policy) {
        if (policy == null || policy.getOrderId() == null) {
            return;
        }
        var info = orderInfoMapper.selectById(policy.getOrderId());
        if (info == null) {
            return;
        }
        LocalDate nearestExpiry = policyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>()
                .eq(CarInsurancePolicy::getOrderId, policy.getOrderId())
                .eq(CarInsurancePolicy::getStatus, POLICY_STATUS_EFFECTIVE)
                .isNotNull(CarInsurancePolicy::getExpiryDate))
            .stream()
            .map(CarInsurancePolicy::getExpiryDate)
            .min(LocalDate::compareTo)
            .orElse(null);
        info.setInsuranceExpireDate(nearestExpiry);
        orderInfoMapper.updateById(info);
    }
    private CarOrder requireAccessibleOrder(Long orderId) {
        CarOrder order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new ServiceException("关联订单不存在");
        }
        if (!isAccessibleOrder(order)) {
            throw new ServiceException("无权访问当前订单的保险数据");
        }
        return order;
    }

    private CarInsuranceProduct requireProduct(Long id) { CarInsuranceProduct product = productMapper.selectById(id); if (product == null) throw new ServiceException("保险产品不存在"); return product; }
    private CarInsurancePolicy requirePolicy(Long id) {
        CarInsurancePolicy policy = policyMapper.selectById(id);
        if (policy == null) {
            throw new ServiceException("保单不存在");
        }
        List<Long> handlerIds = scopedHandlerIds();
        if (handlerIds != null && (handlerIds.isEmpty() || !handlerIds.contains(policy.getHandlerSysUserId()))) {
            throw new ServiceException("无权访问当前保单");
        }
        return policy;
    }

    /** 保单由保险经办人创建，主管按本部门经办人范围查看，避免主管页面只显示本人数据。 */
    private void applyPolicyScope(LambdaQueryWrapper<CarInsurancePolicy> query) {
        List<Long> handlerIds = scopedHandlerIds();
        if (handlerIds == null) return;
        if (handlerIds.isEmpty()) {
            query.apply("1 = 0");
        } else {
            query.in(CarInsurancePolicy::getHandlerSysUserId, handlerIds);
        }
    }

    /**
     * 工作台统计与理赔列表必须复用保单数据权限，不能直接查询全量事件表。
     * 理赔事件只保存 policyId，先限定可见保单再读取事件，保证专员不会看到其他部门的理赔数据。
     */
    private List<CarInsurancePolicy> listScopedPolicies() {
        LambdaQueryWrapper<CarInsurancePolicy> query = new LambdaQueryWrapper<>();
        applyPolicyScope(query);
        return policyMapper.selectList(query);
    }

    private boolean isAccessibleOrder(CarOrder order) {
        return departmentTaskScopePolicy.canAccessCurrentHandler(order.getHandlerSysUserId());
    }

    private void applyOrderScope(LambdaQueryWrapper<CarOrder> query) {
        DepartmentTaskScopePolicy.Scope scope = DepartmentTaskScopePolicy.resolveCurrent();
        switch (scope.type()) {
            case ALL -> { }
            case NONE -> query.apply("1 = 0");
            case SELF -> query.and(item -> item.eq(CarOrder::getHandlerSysUserId, scope.userId())
                .or().isNull(CarOrder::getHandlerSysUserId));
            case DEPARTMENT -> {
                List<Long> handlerIds = departmentTaskScopePolicy.resolveCurrentHandlerIds();
                if (handlerIds == null || handlerIds.isEmpty()) query.apply("1 = 0");
                else query.in(CarOrder::getHandlerSysUserId, handlerIds);
            }
        }
    }

    private List<Long> scopedHandlerIds() {
        return departmentTaskScopePolicy.resolveCurrentHandlerIds();
    }
}
