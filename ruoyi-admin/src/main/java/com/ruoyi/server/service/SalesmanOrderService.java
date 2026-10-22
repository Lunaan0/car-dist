package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarFinanceCase;
import com.ruoyi.server.entity.domain.CarInsurancePolicy;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderFlowLog;
import com.ruoyi.server.entity.domain.CarOrderInfo;
import com.ruoyi.server.entity.domain.CarOrderLicense;
import com.ruoyi.server.entity.domain.CarVariant;
import com.ruoyi.server.entity.domain.DistAccessoryOrder;
import com.ruoyi.server.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.server.entity.dto.SalesmanAccessoryOrderProgressDTO;
import com.ruoyi.server.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.server.entity.vo.SalesmanAccessoryOrderVO;
import com.ruoyi.server.entity.vo.SalesmanAccessoryOrderPageVO;
import com.ruoyi.server.entity.vo.SalesmanAccessoryOrderStatisticsVO;
import com.ruoyi.server.entity.vo.SalesmanAccessoryOrderCommissionVO;
import com.ruoyi.server.entity.vo.StoreAccessoryOrderExportVO;
import com.ruoyi.server.entity.vo.StoreServiceTechnicianRaw;
import com.ruoyi.server.entity.vo.SalesmanCarOrderDetailVO;
import com.ruoyi.server.entity.vo.SalesmanCarOrderVO;
import com.ruoyi.server.entity.vo.StoreCarOrderExportVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.AccessoryOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.mapper.CarFinanceCaseMapper;
import com.ruoyi.server.mapper.CarInsurancePolicyMapper;
import com.ruoyi.server.mapper.CarModelMapper;
import com.ruoyi.server.mapper.CarOrderFlowLogMapper;
import com.ruoyi.server.mapper.CarOrderInfoMapper;
import com.ruoyi.server.mapper.CarOrderLicenseMapper;
import com.ruoyi.server.mapper.CarVariantMapper;
import com.ruoyi.server.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.server.mapper.DistAccessoryOrderMapper;
import com.ruoyi.server.mapper.DistAccessoryMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistServiceTechnicianMapper;
import com.ruoyi.server.service.IDistStoreService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.ICartService;
import com.ruoyi.server.service.IBusinessOutboxService;
import com.ruoyi.server.mq.BusinessEventRouting;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.Optional;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.Date;
import java.util.stream.Collectors;

/**
 * 业务员订单查询实现。
 * <p>所有读取均以订单归属业务员为边界；门店仅用于校验业务员身份仍有效，
 * 不能通过订单编号读取同店其他业务员处理的订单。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanOrderService {

    private static final DateTimeFormatter STORE_ORDER_EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final CarOrderFlowLogMapper carOrderFlowLogMapper;
    private final CarFinanceCaseMapper carFinanceCaseMapper;
    private final CarInsurancePolicyMapper carInsurancePolicyMapper;
    private final CarOrderLicenseMapper carOrderLicenseMapper;
    private final CarVariantMapper carVariantMapper;
    private final CarModelMapper carModelMapper;
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final DistAccessoryMapper accessoryMapper;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    private final StoreAccessoryInventoryService storeAccessoryInventoryService;
    private final ICartService cartService;

    @Autowired(required = false)
    private DistServiceTechnicianMapper technicianMapper;

    @Autowired(required = false)
    private TechnicianOrderService technicianOrderService;

    /**
     * 配件订单由业务员确认完成时也要进入技师绩效投影。Outbox Bean 在正式应用中必然存在，
     * 但保留可选注入可兼容不启用消息基础设施的离线单测构造；实时聚合仍是页面最终来源。
     */
    @Autowired(required = false)
    private IBusinessOutboxService outboxService;

    public IPage<SalesmanCarOrderVO> listCarOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO) {
        // 获取到当前的业务员
        DistUser salesman = salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        // 这里是通过关键词，例如姓名，手机号去匹配客户，这里获取到的存在消费客户ID
        Set<Long> matchedCustomerIds = findCustomerIds(queryDTO.getKeyword());
        // Query DTO 已完成编码到枚举的绑定，查询直接使用枚举，禁止再经文案反向解析。
        CarOrderStatus status = queryDTO.getCarOrderStatus();

        Page<CarOrder> page = carOrderMapper.selectPage(new Page<>(PageUtils.normalizePageNum(queryDTO.getPageNum()),
            PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 50)),
            new LambdaQueryWrapper<CarOrder>()
                // 购车订单的 referrerUserId 即下单时锁定的来源业务员。
                .eq(CarOrder::getReferrerUserId, salesmanId)
                // 与详情权限保持一致：业务员调店后不能继续查看旧门店订单。
                .eq(CarOrder::getStoreId, salesman.getStoreId())
                .eq(status != null, CarOrder::getOrderStatus, status)
                .and(StringUtils.hasText(queryDTO.getKeyword()), wrapper -> wrapper
                    .like(CarOrder::getOrderNo, queryDTO.getKeyword().trim())
                    .or().in(!matchedCustomerIds.isEmpty(), CarOrder::getCustomerUserId, matchedCustomerIds)
                    .or().in(!matchedCustomerIds.isEmpty(), CarOrder::getUserId, matchedCustomerIds))
                .orderByDesc(CarOrder::getCreateTime));
        Map<Long, CarOrderInfo> infoMap = listOrderInfos(page.getRecords());
        Map<Long, CarVariant> variantMap = listVariants(infoMap.values());
        Map<Long, DistUser> customerMap = listCustomers(page.getRecords());
        return copyPage(page, order -> toCarOrderVO(order, infoMap.get(order.getId()), variantMap, customerMap,
            null, null, null, null, null));
    }

    public SalesmanCarOrderDetailVO getCarOrderDetail(Long salesmanId, Long orderId) {
        DistUser salesman = salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        CarOrder order = carOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getReferrerUserId(), salesmanId)
            || !Objects.equals(order.getStoreId(), salesman.getStoreId())) {
            throw new ServiceException("购车订单不存在或不属于当前业务员");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        Map<Long, CarVariant> variantMap = info == null || info.getVariantId() == null ? Collections.emptyMap()
            : mapById(carVariantMapper.selectList(new LambdaQueryWrapper<CarVariant>()
                .in(CarVariant::getId, Collections.singleton(info.getVariantId()))), CarVariant::getId);
        Map<Long, DistUser> customerMap = listCustomers(Collections.singletonList(order));
        // 补充门店名称、支付方式、销售顾问信息、车型品牌名称
        DistStore store = distStoreService.getById(order.getStoreId());
        String followerPhone = info != null && info.getFollowerId() != null
            ? Optional.ofNullable(distUserService.getById(info.getFollowerId())).map(DistUser::getPhone).orElse(null) : null;
        Map<Long, CarModel> modelMap = listModels(variantMap);
        String modelName = info == null || info.getVariantId() == null ? null
            : Optional.ofNullable(variantMap.get(info.getVariantId()))
                .map(v -> modelMap.get(v.getModelId())).map(CarModel::getName).orElse(null);
        SalesmanCarOrderDetailVO detail = new SalesmanCarOrderDetailVO();
        detail.setOrder(toCarOrderVO(order, info, variantMap, customerMap,
            store == null ? null : store.getStoreName(), order.getPaymentType(),
            info == null ? null : info.getFollowerName(), followerPhone, modelName));
        detail.setOrderInfo(info);
        detail.setFinanceCase(loadLatestFinanceCase(orderId));
        detail.setInsurancePolicy(loadLatestInsurancePolicy(orderId));
        detail.setOrderLicense(loadLatestOrderLicense(orderId));
        detail.setFlowLogs(carOrderFlowLogMapper.selectList(new LambdaQueryWrapper<CarOrderFlowLog>()
            .eq(CarOrderFlowLog::getOrderId, orderId)
            .orderByAsc(CarOrderFlowLog::getStepCode)
            .orderByAsc(CarOrderFlowLog::getId)));
        return detail;
    }

    public SalesmanAccessoryOrderPageVO listAccessoryOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        // LambdaQueryWrapper 的参数会在调用前全部求值；先提取可空编码，避免未传筛选条件时调用枚举方法。
        Integer accessoryOrderStatusCode = queryDTO.getAccessoryOrderStatus() == null
            ? null : queryDTO.getAccessoryOrderStatus().getCode();
        Page<DistAccessoryOrder> pageRequest = new Page<>(PageUtils.normalizePageNum(queryDTO.getPageNum()),
            PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 50));
        // 产生分佣后，台账受益人就是订单在业务员端的冻结归属。这里不再用订单负责人或当前门店反推，
        // 否则上级业务员分佣和业务员调店后的历史订单都会被错误排除。
        IPage<DistAccessoryOrder> page = accessoryOrderMapper.selectSalesmanCommissionOrderPage(pageRequest,
            salesmanId, accessoryOrderStatusCode,
            StringUtils.hasText(queryDTO.getKeyword()) ? queryDTO.getKeyword().trim() : null);
        Map<Long, List<DistAccessoryOrderItem>> items = listAccessoryItems(page.getRecords());
        IPage<SalesmanAccessoryOrderVO> resultPage = copyPage(page,
            order -> toAccessoryOrderVO(order, items.get(order.getId()), null, null, null, null));
        applyCommissionAmounts(salesmanId, resultPage.getRecords());
        LocalDate today = LocalDate.now();
        SalesmanAccessoryOrderStatisticsVO statistics = accessoryOrderMapper.selectSalesmanCommissionOrderStatistics(
            salesmanId, today.atStartOfDay(), today.plusDays(1).atStartOfDay(), today.withDayOfMonth(1).atStartOfDay());
        return SalesmanAccessoryOrderPageVO.builder()
            .records(resultPage.getRecords()).total(resultPage.getTotal()).pages(resultPage.getPages())
            .current(resultPage.getCurrent()).size(resultPage.getSize())
            .todayOrderCount(statistics == null ? 0L : zeroIfNull(statistics.getTodayOrderCount()))
            .todayCommissionCents(statistics == null ? 0L : zeroIfNull(statistics.getTodayCommissionCents()))
            .monthCommissionCents(statistics == null ? 0L : zeroIfNull(statistics.getMonthCommissionCents()))
            .build();
    }

    public SalesmanAccessoryOrderVO getAccessoryOrderDetail(Long salesmanId, Long orderId) {
        salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !accessoryOrderMapper.existsSalesmanCommissionOrder(salesmanId, orderId)) {
            throw new ServiceException("配件订单不存在或不属于当前业务员");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
            .eq(DistAccessoryOrderItem::getOrderId, orderId).orderByAsc(DistAccessoryOrderItem::getId));
        // 补充客户信息
        DistUser customer = order.getUserId() != null ? distUserService.getById(order.getUserId()) : null;
        SalesmanAccessoryOrderVO result = toAccessoryOrderVO(order, items, order.getDeliveryMethod(),
            customer == null ? null : displayName(customer),
            customer == null ? null : customer.getPhone(),
            customer == null ? null : customer.getAvatar());
        result.setTechnician(toTechnicianRaw(order.getTechnicianId()));
        applyCommissionAmounts(salesmanId, Collections.singletonList(result));
        return result;
    }

    public List<com.ruoyi.server.entity.vo.ServiceTechnicianCandidateVO> listAccessoryTechnicianCandidatesForStore(
        Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前门店");
        }
        if (technicianOrderService == null) {
            throw new ServiceException("技师派单服务暂不可用");
        }
        return technicianOrderService.listCandidates("accessory", orderId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignAccessoryTechnicianForStore(Long storeUserId, Long orderId, Long technicianId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前门店");
        }
        if (technicianOrderService == null) {
            throw new ServiceException("技师派单服务暂不可用");
        }
        technicianOrderService.assign("accessory", orderId, technicianId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void recordAccessoryOrderProgress(Long salesmanId, Long orderId,
                                             SalesmanAccessoryOrderProgressDTO progressDTO) {
        DistUser salesman = salesmanStoreAccessService.requireActiveSalesmanStore(salesmanId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        // 分佣受益只授予查询权；履约写操作仍由订单负责人在所属门店内执行，避免上级分佣人员误推进订单。
        if (order == null || !Objects.equals(order.getSalesmanId(), salesmanId)
            || !Objects.equals(order.getStoreId(), salesman.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前业务员");
        }
        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<DistAccessoryOrder> update = new LambdaUpdateWrapper<DistAccessoryOrder>()
            // 负责人和门店同时写入更新条件，防止权限校验后订单被转派而旧负责人继续推进。
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getStoreId, salesman.getStoreId())
            .eq(DistAccessoryOrder::getSalesmanId, salesmanId);
        switch (progressDTO.getAction()) {
            case "paid" -> {
                // 付款只能将待付款订单首次推进到处理中；已存在付款时间时禁止重复确认。
                if (AccessoryOrderStatus.fromCode(order.getOrderStatus()) != AccessoryOrderStatus.WAIT_PAY || order.getPaidAt() != null) {
                    throw new ServiceException("当前配件订单不能重复确认付款");
                }
                // 将读取时的状态和空时间一并写入 WHERE，防止并发请求重复确认付款。
                update.eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.WAIT_PAY.getCode())
                    .isNull(DistAccessoryOrder::getPaidAt)
                    .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.PAID.getCode())
                    .set(DistAccessoryOrder::getPaidAt, now);
            }
            case "shipped" -> {
                // 技师人工指派后，状态 1 + technician_id 非空表示“等待技师确认接单”。
                // 此阶段禁止业务员越过确认直接写入发货，状态 1 -> 2 只能由技师确认接口完成。
                if (AccessoryOrderStatus.fromCode(order.getOrderStatus()) != AccessoryOrderStatus.PAID
                    || order.getPaidAt() == null || order.getShippedAt() != null) {
                    throw new ServiceException("配件订单当前不能确认发货");
                }
                throw new ServiceException(order.getTechnicianId() == null
                    ? "配件订单须先指派技师，由技师确认接单后进入配送中"
                    : "请等待已指派技师确认接单");
            }
            case "installed" -> {
                // 安装是可选履约节点，但一旦记录不可覆盖，且必须发生在实际发货之后。
                if (AccessoryOrderStatus.fromCode(order.getOrderStatus()) != AccessoryOrderStatus.SHIPPED
                    || order.getShippedAt() == null || order.getInstalledAt() != null || order.getTechnicianId() == null) {
                    throw new ServiceException("配件订单须发货后才能确认安装");
                }
                update.eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.SHIPPED.getCode())
                    .isNotNull(DistAccessoryOrder::getShippedAt)
                    .isNull(DistAccessoryOrder::getInstalledAt)
                    .set(DistAccessoryOrder::getInstalledAt, now);
            }
            case "completed" -> {
                // 完成以发货为最低前置条件；是否安装由订单实际履约方式决定，不强制要求安装时间。
                if (AccessoryOrderStatus.fromCode(order.getOrderStatus()) != AccessoryOrderStatus.SHIPPED
                    || order.getShippedAt() == null || order.getCompletedAt() != null || order.getTechnicianId() == null) {
                    throw new ServiceException("配件订单须发货后才能确认完成");
                }
                update.eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.SHIPPED.getCode())
                    .isNotNull(DistAccessoryOrder::getShippedAt)
                    .isNull(DistAccessoryOrder::getCompletedAt)
                    .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.COMPLETED.getCode())
                    .set(DistAccessoryOrder::getCompletedAt, now);
            }
            default -> throw new ServiceException("进度动作不合法");
        }
        // 条件更新失败表示数据已被其他请求推进，不能继续基于过期快照写入。
        if (accessoryOrderMapper.update(null, update) != 1) {
            throw new ServiceException("配件订单状态已变化，请刷新后重试");
        }
        if ("completed".equals(progressDTO.getAction())) {
            appendAccessoryCompletionEvent(orderId, order.getTechnicianId(), now);
        }
    }

    /**
     * 业务员完成配件履约后发布统一技师服务完成事实。幂等键固定为订单 ID，
     * 与技师端、后台订单中心共用同一事件，重复点击或重试不会产生第二条事件。
     */
    private void appendAccessoryCompletionEvent(Long orderId, Long technicianId, LocalDateTime completedAt) {
        if (outboxService == null) {
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderId", orderId);
        payload.put("technicianId", technicianId);
        payload.put("completedAt", completedAt);
        outboxService.append("accessory_order", orderId,
            BusinessEventRouting.ACCESSORY_ORDER_COMPLETED,
            BusinessEventRouting.ACCESSORY_ORDER_COMPLETED + ":" + orderId,
            payload);
    }

    public IPage<SalesmanCarOrderVO> listCarOrdersForStore(Long storeUserId, SalesmanOrderQueryDTO queryDTO) {
        DistUser storeUser = requireStoreUser(storeUserId);
        Set<Long> matchedCustomerIds = findCustomerIds(queryDTO.getKeyword());
        Set<Long> matchedVinOrderIds = findCarOrderIdsByVin(queryDTO.getKeyword(), storeUser.getStoreId());
        CarOrderStatus status = queryDTO.getCarOrderStatus();
        Page<CarOrder> page = carOrderMapper.selectPage(new Page<>(PageUtils.normalizePageNum(queryDTO.getPageNum()),
            PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 50)),
            new LambdaQueryWrapper<CarOrder>()
                .eq(CarOrder::getStoreId, storeUser.getStoreId())
                .eq(status != null, CarOrder::getOrderStatus, status)
                .and(StringUtils.hasText(queryDTO.getKeyword()), wrapper -> {
                    wrapper.like(CarOrder::getOrderNo, queryDTO.getKeyword().trim());
                    if (!matchedCustomerIds.isEmpty()) {
                        wrapper.or().in(CarOrder::getCustomerUserId, matchedCustomerIds)
                            .or().in(CarOrder::getUserId, matchedCustomerIds);
                    }
                    if (!matchedVinOrderIds.isEmpty()) {
                        wrapper.or().in(CarOrder::getId, matchedVinOrderIds);
                    }
                })
                .orderByDesc(CarOrder::getCreateTime)
                .orderByDesc(CarOrder::getId));
        Map<Long, CarOrderInfo> infoMap = listOrderInfos(page.getRecords());
        Map<Long, CarVariant> variantMap = listVariants(infoMap.values());
        Map<Long, DistUser> customerMap = listCustomers(page.getRecords());
        return copyPage(page, order -> toCarOrderVO(order, infoMap.get(order.getId()), variantMap, customerMap,
            null, null, null, null, null));
    }

    public SalesmanCarOrderDetailVO getCarOrderDetailForStore(Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        CarOrder order = carOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("购车订单不存在或不属于当前门店");
        }
        CarOrderInfo info = carOrderInfoMapper.selectById(orderId);
        Map<Long, CarVariant> variantMap = info == null || info.getVariantId() == null ? Collections.emptyMap()
            : mapById(carVariantMapper.selectList(new LambdaQueryWrapper<CarVariant>()
                .in(CarVariant::getId, Collections.singleton(info.getVariantId()))), CarVariant::getId);
        // 补充门店名称、支付方式、销售顾问信息、车型品牌名称
        DistStore store = distStoreService.getById(order.getStoreId());
        String followerPhone = info != null && info.getFollowerId() != null
            ? Optional.ofNullable(distUserService.getById(info.getFollowerId())).map(DistUser::getPhone).orElse(null) : null;
        Map<Long, CarModel> modelMap = listModels(variantMap);
        String modelName = info == null || info.getVariantId() == null ? null
            : Optional.ofNullable(variantMap.get(info.getVariantId()))
                .map(v -> modelMap.get(v.getModelId())).map(CarModel::getName).orElse(null);
        SalesmanCarOrderDetailVO detail = new SalesmanCarOrderDetailVO();
        detail.setOrder(toCarOrderVO(order, info, variantMap, listCustomers(Collections.singletonList(order)),
            store == null ? null : store.getStoreName(), order.getPaymentType(),
            info == null ? null : info.getFollowerName(), followerPhone, modelName));
        detail.setOrderInfo(info);
        detail.setFinanceCase(loadLatestFinanceCase(orderId));
        detail.setInsurancePolicy(loadLatestInsurancePolicy(orderId));
        detail.setOrderLicense(loadLatestOrderLicense(orderId));
        detail.setFlowLogs(carOrderFlowLogMapper.selectList(new LambdaQueryWrapper<CarOrderFlowLog>()
            .eq(CarOrderFlowLog::getOrderId, orderId).orderByAsc(CarOrderFlowLog::getStepCode)
            .orderByAsc(CarOrderFlowLog::getId)));
        return detail;
    }

    /** 校验门店账号可以操作指定购车订单，供门店写接口复用同一数据边界。 */
    public void assertStoreOrder(Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        CarOrder order = orderId == null ? null : carOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("购车订单不存在或不属于当前门店");
        }
    }

    /** 导出当前门店可见的单张购车订单；详情读取会在服务层再次校验门店归属。 */
    public List<StoreCarOrderExportVO> listCarOrderExportForStore(Long storeUserId, Long orderId) {
        SalesmanCarOrderDetailVO detail = getCarOrderDetailForStore(storeUserId, orderId);
        SalesmanCarOrderVO order = detail.getOrder();
        CarOrderInfo info = detail.getOrderInfo();
        return List.of(new StoreCarOrderExportVO(
            order.getOrderNo(),
            order.getOrderStatus() == null ? null : order.getOrderStatus().getMessage(),
            order.getCurrentStep() == null ? null : order.getCurrentStep().getDesc(),
            order.getCustomerName(), order.getCustomerPhone(), order.getStoreName(),
            order.getModelName(), order.getVariantName(),
            info == null ? null : info.getPackageName(),
            info == null ? null : info.getVehicleColor(), info == null ? null : info.getVin(),
            paymentTypeText(order.getPaymentType()),
            moneyCents(info == null ? null : info.getCarPriceCents()),
            moneyCents(info == null ? null : info.getDownPaymentCents()),
            moneyCents(order.getDepositAmountCents()), moneyCents(order.getUpfrontPaymentCents()),
            moneyCents(info == null ? null : info.getLoanAmountCents()),
            moneyCents(info == null ? null : info.getMonthlyPaymentCents()),
            moneyCents(info == null ? null : firstNonNull(info.getConfirmedPurchaseTaxCents(), info.getQuotedPurchaseTaxCents())),
            moneyCents(info == null ? null : firstNonNull(info.getConfirmedInsuranceCents(), info.getQuotedInsuranceCents())),
            moneyCents(info == null ? null : firstNonNull(info.getConfirmedLicenseFeeCents(), info.getQuotedLicenseFeeCents())),
            moneyCents(order.getTotalAmount()),
            formatExportTime(order.getCreateTime()), formatExportTime(order.getOrderPaidTime()),
            formatExportTime(order.getDepositPaidTime()), formatExportTime(order.getContractSignedTime()),
            formatExportTime(order.getFinalPaymentPaidTime()), formatExportTime(order.getDeliveredTime())));
    }

    private String paymentTypeText(PaymentType paymentType) {
        if (paymentType == null) {
            return null;
        }
        return switch (paymentType) {
            case FULL -> "全款";
            case LOAN -> "按揭贷款";
            case FREE_CAR -> "免费车";
        };
    }

    private String moneyCents(Long cents) {
        return cents == null ? null : BigDecimal.valueOf(cents, 2).toPlainString();
    }

    private String formatExportTime(LocalDateTime time) {
        return time == null ? null : time.format(STORE_ORDER_EXPORT_TIME_FORMAT);
    }

    private String formatExportTime(Date time) {
        return time == null ? null : LocalDateTime.ofInstant(time.toInstant(), ZoneId.systemDefault())
            .format(STORE_ORDER_EXPORT_TIME_FORMAT);
    }

    private Long firstNonNull(Long preferred, Long fallback) {
        return preferred != null ? preferred : fallback;
    }

    public IPage<SalesmanAccessoryOrderVO> listAccessoryOrdersForStore(Long storeUserId, SalesmanOrderQueryDTO queryDTO) {
        DistUser storeUser = requireStoreUser(storeUserId);
        Integer statusCode = queryDTO.getAccessoryOrderStatus() == null ? null : queryDTO.getAccessoryOrderStatus().getCode();
        Page<DistAccessoryOrder> page = accessoryOrderMapper.selectPage(new Page<>(PageUtils.normalizePageNum(queryDTO.getPageNum()),
            PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 50)),
            new LambdaQueryWrapper<DistAccessoryOrder>()
                .eq(DistAccessoryOrder::getStoreId, storeUser.getStoreId())
                .eq(statusCode != null, DistAccessoryOrder::getOrderStatus, statusCode)
                .and(StringUtils.hasText(queryDTO.getKeyword()), wrapper -> wrapper
                    .like(DistAccessoryOrder::getOrderNo, queryDTO.getKeyword().trim())
                    .or().like(DistAccessoryOrder::getReceiverName, queryDTO.getKeyword().trim())
                    .or().like(DistAccessoryOrder::getReceiverPhone, queryDTO.getKeyword().trim()))
                .orderByDesc(DistAccessoryOrder::getCreateTime)
                .orderByDesc(DistAccessoryOrder::getId));
        Map<Long, List<DistAccessoryOrderItem>> items = listAccessoryItems(page.getRecords());
        return copyPage(page, order -> toAccessoryOrderVO(order, items.get(order.getId()),
            null, null, null, null));
    }

    public SalesmanAccessoryOrderVO getAccessoryOrderDetailForStore(Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前门店");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
            .eq(DistAccessoryOrderItem::getOrderId, orderId).orderByAsc(DistAccessoryOrderItem::getId));
        // 补充客户信息
        DistUser customer = order.getUserId() != null ? distUserService.getById(order.getUserId()) : null;
        SalesmanAccessoryOrderVO result = toAccessoryOrderVO(order, items, order.getDeliveryMethod(),
            customer == null ? null : displayName(customer),
            customer == null ? null : customer.getPhone(),
            customer == null ? null : customer.getAvatar());
        result.setTechnician(toTechnicianRaw(order.getTechnicianId()));
        return result;
    }

    /**
     * Exports one accessory order after reusing the store detail authorization check.
     * One spreadsheet row represents one item so quantities and subtotals remain explicit for delivery reconciliation.
     */
    public List<StoreAccessoryOrderExportVO> listAccessoryOrderExportForStore(Long storeUserId, Long orderId) {
        SalesmanAccessoryOrderVO order = getAccessoryOrderDetailForStore(storeUserId, orderId);
        String orderStatus = resolveAccessoryStatusText(order.getOrderStatus());
        String createTime = order.getCreateTime() == null ? null : LocalDateTime.ofInstant(order.getCreateTime().toInstant(),
            ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String payAmount = moneyText(order.getPayAmount() == null ? order.getTotalAmount() : order.getPayAmount());
        List<DistAccessoryOrderItem> items = order.getItems();
        if (items == null || items.isEmpty()) {
            return List.of(new StoreAccessoryOrderExportVO(order.getOrderNo(), orderStatus, createTime,
                order.getReceiverName(), order.getReceiverPhone(), order.getReceiverAddress(), order.getDeliveryMethod(),
                null, null, null, null, null, payAmount));
        }
        return items.stream().map(item -> new StoreAccessoryOrderExportVO(
            order.getOrderNo(), orderStatus, createTime, order.getReceiverName(), order.getReceiverPhone(),
            order.getReceiverAddress(), order.getDeliveryMethod(), item.getAccessoryName(), item.getCategoryName(),
            moneyText(item.getPrice()), item.getQuantity(), moneyText(item.getTotalAmount()), payAmount)).toList();
    }

    private String resolveAccessoryStatusText(Integer status) {
        AccessoryOrderStatus value = status == null ? null : AccessoryOrderStatus.fromCode(status);
        return value == null ? "-" : value.getMessage();
    }

    private String moneyText(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(2).toPlainString();
    }

    public void assignUnassignedAccessoryOrderForStore(Long storeUserId, Long orderId,
                                                        StoreAccessoryOrderAssignDTO assignDTO) {
        DistUser storeUser = requireStoreUser(storeUserId);
        DistUser salesman = distUserService.getById(assignDTO.getSalesmanId());
        if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus()) || !Objects.equals(salesman.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("指定业务员不存在、已停用或不属于当前门店");
        }

        // 只允许分配尚无负责人的订单，避免门店端覆盖已由业务员处理的责任归属。
        int updated = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getStoreId, storeUser.getStoreId())
            .isNull(DistAccessoryOrder::getSalesmanId)
            .set(DistAccessoryOrder::getSalesmanId, salesman.getId()));
        if (updated != 1) {
            throw new ServiceException("配件订单不存在、不属于当前门店或已分配业务员");
        }
    }

    /** 门店端仅可取消本门店尚未付款的配件订单，使用状态条件避免并发下误取消已付款订单。 */
    @Transactional(rollbackFor = Exception.class)
    public void cancelAccessoryOrderForStore(Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        int updated = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getStoreId, storeUser.getStoreId())
            .eq(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.WAIT_PAY.getCode())
            .set(DistAccessoryOrder::getOrderStatus, AccessoryOrderStatus.CANCELED.getCode())
            .set(DistAccessoryOrder::getCanceledAt, LocalDateTime.now())
            .set(DistAccessoryOrder::getCancelReason, "门店取消订单"));
        if (updated != 1) {
            throw new ServiceException("配件订单不存在、不属于当前门店或当前状态不可取消");
        }
        DistAccessoryOrder canceledOrder = accessoryOrderMapper.selectById(orderId);
        if (canceledOrder == null || canceledOrder.getUserId() == null) {
            throw new ServiceException("订单不存在，无法释放购物车商品");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(
            new LambdaQueryWrapper<DistAccessoryOrderItem>().eq(DistAccessoryOrderItem::getOrderId, orderId));
        for (DistAccessoryOrderItem item : items) {
            if (item.getAccessoryId() == null || item.getQuantity() == null || item.getQuantity() < 1
                || accessoryMapper.increaseStock(item.getAccessoryId(), item.getQuantity()) != 1) {
                throw new ServiceException("订单商品不存在，无法归还库存");
            }
            // 门店取消与车主取消使用同一份明细快照回补，不能按购买数量回补可能从未存在的门店库存。
            storeAccessoryInventoryService.restoreForCanceledOrder(storeUser.getStoreId(), item);
        }
        cartService.releaseOrderItems(orderId, canceledOrder.getUserId());
    }

    /** 门店端仅允许有效 STORE 账号查看所属门店的全量订单。 */
    private DistUser requireStoreUser(Long storeUserId) {
        DistUser storeUser = distUserService.getById(storeUserId);
        if (storeUser == null || storeUser.getStoreId() == null || storeUser.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(storeUser.getStatus())) {
            throw new ServiceException("当前账号不是有效门店账号，不能查看门店订单");
        }
        DistStore store = distStoreService.getById(storeUser.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
        return storeUser;
    }

    private Map<Long, CarOrderInfo> listOrderInfos(List<CarOrder> orders) {
        Set<Long> ids = orders.stream().map(CarOrder::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Collections.emptyMap() : mapById(carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
            .in(CarOrderInfo::getOrderId, ids)), CarOrderInfo::getOrderId);
    }

    private Map<Long, CarVariant> listVariants(Iterable<CarOrderInfo> infos) {
        Set<Long> ids = new java.util.HashSet<>();
        for (CarOrderInfo info : infos) if (info != null && info.getVariantId() != null) ids.add(info.getVariantId());
        return ids.isEmpty() ? Collections.emptyMap() : mapById(carVariantMapper.selectList(new LambdaQueryWrapper<CarVariant>()
            .in(CarVariant::getId, ids)), CarVariant::getId);
    }

    /** 根据 variant 的 modelId 批量查询车型主数据，返回 modelId → CarModel 映射。 */
    private Map<Long, CarModel> listModels(Map<Long, CarVariant> variantMap) {
        Set<Long> modelIds = variantMap.values().stream()
            .map(CarVariant::getModelId).filter(Objects::nonNull).collect(Collectors.toSet());
        return modelIds.isEmpty() ? Collections.emptyMap()
            : mapById(carModelMapper.selectList(new LambdaQueryWrapper<CarModel>().in(CarModel::getId, modelIds)), CarModel::getId);
    }

    private Map<Long, DistUser> listCustomers(List<CarOrder> orders) {
        Set<Long> ids = orders.stream().map(order -> order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId())
            .filter(Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Collections.emptyMap() : mapById(distUserService.listByIds(ids), DistUser::getId);
    }

    /** 先查询匹配的客户，再把客户编号作为订单筛选条件，保证分页总数由数据库正确计算。 */
    private Set<Long> findCustomerIds(String keyword) {
        if (!StringUtils.hasText(keyword)) return Collections.emptySet();
        String value = keyword.trim();
        return distUserService.list(new LambdaQueryWrapper<DistUser>()
                .and(wrapper -> wrapper.like(DistUser::getRealName, value)
                    .or().like(DistUser::getUsername, value)
                    .or().like(DistUser::getPhone, value)))
            .stream().map(DistUser::getId).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /**
     * 门店订单中心的购车订单搜索框提示支持车架号，因此这里额外从车辆快照表匹配 VIN，
     * 再将命中的订单 ID 限定回当前门店范围，避免跨门店把其它订单带进来。
     */
    private Set<Long> findCarOrderIdsByVin(String keyword, Long storeId) {
        if (!StringUtils.hasText(keyword)) return Collections.emptySet();
        String value = keyword.trim();
        Set<Long> orderIds = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
                .select(CarOrderInfo::getOrderId)
                .like(CarOrderInfo::getVin, value))
            .stream().map(CarOrderInfo::getOrderId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (orderIds.isEmpty()) {
            return Collections.emptySet();
        }
        return carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId)
                .in(CarOrder::getId, orderIds))
            .stream().map(CarOrder::getId).collect(Collectors.toSet());
    }

    private Map<Long, List<DistAccessoryOrderItem>> listAccessoryItems(List<DistAccessoryOrder> orders) {
        Set<Long> ids = orders.stream().map(DistAccessoryOrder::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) return Collections.emptyMap();
        return accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
                .in(DistAccessoryOrderItem::getOrderId, ids).orderByAsc(DistAccessoryOrderItem::getId))
            .stream().collect(Collectors.groupingBy(DistAccessoryOrderItem::getOrderId));
    }

    /**
     * 构建购车订单 VO。
     *
     * <p>storeName / paymentType / followerName / followerPhone / modelName 为可选补充字段，
     * 列表场景传 null 即可，详情场景由调用方填充。</p>
     */
    private SalesmanCarOrderVO toCarOrderVO(CarOrder order, CarOrderInfo info, Map<Long, CarVariant> variants,
                                             Map<Long, DistUser> customers,
                                             String storeName, PaymentType paymentType,
                                             String followerName, String followerPhone,
                                             String modelName) {
        Long customerId = order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        DistUser customer = customers.get(customerId);
        CarVariant variant = info == null ? null : variants.get(info.getVariantId());
        return SalesmanCarOrderVO.builder().id(order.getId()).orderNo(order.getOrderNo())
            .customerName(customer == null ? null : displayName(customer)).customerPhone(customer == null ? null : customer.getPhone())
            .variantId(info == null ? null : info.getVariantId()).variantName(variant == null ? null : variant.getName())
            .orderStatus(order.getOrderStatus()).currentStep(info == null ? null : info.getCurrentStep())
            .totalAmount(order.getTotalAmount()).createTime(order.getCreateTime()).orderPaidTime(order.getOrderPaidTime())
            .purchaseStage(order.getPurchaseStage()).depositAmountCents(order.getDepositAmountCents())
            .upfrontPaymentCents(info == null ? null : info.getUpfrontPaymentCents())
            .depositPaidTime(order.getDepositPaidTime())
            .contractSignedTime(order.getContractSignedTime()).finalPaymentPaidTime(order.getFinalPaymentPaidTime())
            .deliveredTime(order.getDeliveredTime())
            .storeName(storeName).paymentType(paymentType)
            .followerName(followerName).followerPhone(followerPhone)
            .modelName(modelName)
            .build();
    }

    /**
     * 构建配件订单 VO。
     *
     * <p>deliveryMethod / customerName / customerPhone / customerAvatar 为可选补充字段，
     * 列表场景传 null 即可，详情场景由调用方填充。</p>
     */
    private SalesmanAccessoryOrderVO toAccessoryOrderVO(DistAccessoryOrder order, List<DistAccessoryOrderItem> items,
                                                         String deliveryMethod,
                                                         String customerName, String customerPhone, String customerAvatar) {
        return SalesmanAccessoryOrderVO.builder().id(order.getId()).orderNo(order.getOrderNo()).orderStatus(order.getOrderStatus())
            .payType(order.getPayType()).totalAmount(order.getTotalAmount()).discountAmount(order.getDiscountAmount())
            .payAmount(order.getPayAmount()).receiverName(order.getReceiverName()).receiverPhone(order.getReceiverPhone())
            .receiverAddress(order.getReceiverAddress()).createTime(order.getCreateTime()).paidAt(order.getPaidAt())
            .shippedAt(order.getShippedAt()).installedAt(order.getInstalledAt()).completedAt(order.getCompletedAt())
            .technicianId(order.getTechnicianId())
            .deliveryMethod(deliveryMethod)
            .customerName(customerName).customerPhone(customerPhone).customerAvatar(customerAvatar)
            .items(items == null ? Collections.emptyList() : items).build();
    }

    private StoreServiceTechnicianRaw toTechnicianRaw(Long technicianId) {
        if (technicianId == null || technicianMapper == null) return null;
        com.ruoyi.server.entity.domain.DistServiceTechnician source = technicianMapper.selectById(technicianId);
        if (source == null || !"0".equals(source.getDelFlag())) return null;
        StoreServiceTechnicianRaw result = new StoreServiceTechnicianRaw();
        result.setId(source.getId());
        result.setUserId(source.getUserId());
        result.setName(source.getName());
        result.setPhone(source.getPhone());
        result.setAvatar(source.getAvatar());
        result.setServiceTypes(source.getServiceTypes());
        result.setServiceArea(source.getServiceArea());
        result.setSkillSummary(source.getSkillSummary());
        var performance = technicianMapper.selectLivePerformance(technicianId);
        result.setRating(performance == null ? source.getRating() : performance.getRating());
        result.setServiceCount(performance == null ? source.getServiceCount() : performance.getServiceCount());
        result.setRescueCount(performance == null ? source.getRescueCount() : performance.getRescueCount());
        result.setMaintenanceCount(performance == null ? source.getMaintenanceCount() : performance.getMaintenanceCount());
        return result;
    }

    /** 批量回填当前业务员在每个订单下的实际分佣，避免列表逐单查询。 */
    private void applyCommissionAmounts(Long salesmanId, List<SalesmanAccessoryOrderVO> orders) {
        List<Long> orderIds = orders.stream().map(SalesmanAccessoryOrderVO::getId).filter(Objects::nonNull).toList();
        if (orderIds.isEmpty()) {
            return;
        }
        Map<Long, Long> amountIndex = accessoryOrderMapper.selectSalesmanCommissionAmounts(salesmanId, orderIds)
            .stream().collect(Collectors.toMap(
                SalesmanAccessoryOrderCommissionVO::getOrderId,
                SalesmanAccessoryOrderCommissionVO::getCommissionAmountCents));
        orders.forEach(order -> order.setCommissionAmountCents(amountIndex.getOrDefault(order.getId(), 0L)));
    }

    private long zeroIfNull(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * 详情页要展示当前流程节点的原始业务事实，因此这里把订单关联的金融、保险、牌证主记录直接带出。
     *
     * <p>若历史上存在重复建档，按主键倒序取最新一条，保证前端看到的是当前快照。</p>
     */
    private CarFinanceCase loadLatestFinanceCase(Long orderId) {
        return carFinanceCaseMapper.selectOne(new LambdaQueryWrapper<CarFinanceCase>()
            .eq(CarFinanceCase::getOrderId, orderId)
            .orderByDesc(CarFinanceCase::getId)
            .last("limit 1"));
    }

    private CarInsurancePolicy loadLatestInsurancePolicy(Long orderId) {
        return carInsurancePolicyMapper.selectOne(new LambdaQueryWrapper<CarInsurancePolicy>()
            .eq(CarInsurancePolicy::getOrderId, orderId)
            .orderByDesc(CarInsurancePolicy::getId)
            .last("limit 1"));
    }

    private CarOrderLicense loadLatestOrderLicense(Long orderId) {
        return carOrderLicenseMapper.selectOne(new LambdaQueryWrapper<CarOrderLicense>()
            .eq(CarOrderLicense::getOrderId, orderId)
            .orderByDesc(CarOrderLicense::getId)
            .last("limit 1"));
    }

    private String displayName(DistUser user) { return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername(); }
    private <T, R> IPage<R> copyPage(IPage<T> source, Function<T, R> mapper) {
        Page<R> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(mapper).collect(Collectors.toList()));
        return result;
    }
    private <T> Map<Long, T> mapById(List<T> values, Function<T, Long> id) {
        Map<Long, T> result = new HashMap<>();
        for (T value : values) if (value != null && id.apply(value) != null) result.put(id.apply(value), value);
        return result;
    }
}
