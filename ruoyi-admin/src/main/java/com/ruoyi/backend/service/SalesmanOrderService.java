package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarFinanceCase;
import com.ruoyi.backend.entity.domain.CarInsurancePolicy;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderFlowLog;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.SalesmanOrderQueryDTO;
import com.ruoyi.backend.entity.dto.SalesmanAccessoryOrderProgressDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryOrderAssignDTO;
import com.ruoyi.backend.entity.vo.SalesmanAccessoryOrderVO;
import com.ruoyi.backend.entity.vo.SalesmanCarOrderDetailVO;
import com.ruoyi.backend.entity.vo.SalesmanCarOrderVO;
import com.ruoyi.backend.enums.CarOrderStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.OrderStatus;
import com.ruoyi.backend.enums.PaymentType;
import com.ruoyi.backend.mapper.CarFinanceCaseMapper;
import com.ruoyi.backend.mapper.CarInsurancePolicyMapper;
import com.ruoyi.backend.mapper.CarModelMapper;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.CarVariantMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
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
import java.util.stream.Collectors;

/**
 * 业务员订单查询实现。
 * <p>所有读取均以订单归属业务员为边界；门店仅用于校验业务员身份仍有效，
 * 不能通过订单编号读取同店其他业务员处理的订单。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanOrderService {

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

    public IPage<SalesmanCarOrderVO> listCarOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO) {
        // 获取到当前的业务员
        DistUser salesman = requireSalesmanStore(salesmanId);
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
        DistUser salesman = requireSalesmanStore(salesmanId);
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

    public IPage<SalesmanAccessoryOrderVO> listAccessoryOrders(Long salesmanId, SalesmanOrderQueryDTO queryDTO) {
        DistUser salesman = requireSalesmanStore(salesmanId);
        // LambdaQueryWrapper 的参数会在调用前全部求值；先提取可空编码，避免未传筛选条件时调用枚举方法。
        Integer accessoryOrderStatusCode = queryDTO.getAccessoryOrderStatus() == null
            ? null : queryDTO.getAccessoryOrderStatus().getCode();
        Page<DistAccessoryOrder> page = accessoryOrderMapper.selectPage(new Page<>(PageUtils.normalizePageNum(queryDTO.getPageNum()),
            PageUtils.normalizePageSize(queryDTO.getPageSize(), 10, 50)),
            new LambdaQueryWrapper<DistAccessoryOrder>()
                // 配件订单在结算时锁定 salesmanId，同店业务员之间不可互相查看。
                .eq(DistAccessoryOrder::getSalesmanId, salesmanId)
                // 与详情和进度权限使用相同门店边界，防止调店后的历史订单出现在列表。
                .eq(DistAccessoryOrder::getStoreId, salesman.getStoreId())
                // DTO 使用枚举保证状态值受控，数据库查询仍按原始整数编码执行。
                .eq(accessoryOrderStatusCode != null, DistAccessoryOrder::getOrderStatus, accessoryOrderStatusCode)
                .and(StringUtils.hasText(queryDTO.getKeyword()), wrapper -> wrapper
                    .like(DistAccessoryOrder::getOrderNo, queryDTO.getKeyword().trim())
                    .or().like(DistAccessoryOrder::getReceiverName, queryDTO.getKeyword().trim())
                    .or().like(DistAccessoryOrder::getReceiverPhone, queryDTO.getKeyword().trim()))
                .orderByDesc(DistAccessoryOrder::getCreateTime));
        Map<Long, List<DistAccessoryOrderItem>> items = listAccessoryItems(page.getRecords());
        return copyPage(page, order -> toAccessoryOrderVO(order, items.get(order.getId()),
            null, null, null, null));
    }

    public SalesmanAccessoryOrderVO getAccessoryOrderDetail(Long salesmanId, Long orderId) {
        DistUser salesman = requireSalesmanStore(salesmanId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getSalesmanId(), salesmanId)
            || !Objects.equals(order.getStoreId(), salesman.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前业务员");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
            .eq(DistAccessoryOrderItem::getOrderId, orderId).orderByAsc(DistAccessoryOrderItem::getId));
        // 补充客户信息
        DistUser customer = order.getUserId() != null ? distUserService.getById(order.getUserId()) : null;
        return toAccessoryOrderVO(order, items, order.getDeliveryMethod(),
            customer == null ? null : displayName(customer),
            customer == null ? null : customer.getPhone(),
            customer == null ? null : customer.getAvatar());
    }

    public void recordAccessoryOrderProgress(Long salesmanId, Long orderId,
                                             SalesmanAccessoryOrderProgressDTO progressDTO) {
        DistUser salesman = requireSalesmanStore(salesmanId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !Objects.equals(order.getSalesmanId(), salesmanId)
            || !Objects.equals(order.getStoreId(), salesman.getStoreId())) {
            throw new ServiceException("配件订单不存在或不属于当前业务员");
        }
        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<DistAccessoryOrder> update = new LambdaUpdateWrapper<DistAccessoryOrder>()
            // 归属业务员也写入条件更新，防止订单转派后旧负责人继续推进进度。
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getStoreId, salesman.getStoreId())
            .eq(DistAccessoryOrder::getSalesmanId, salesmanId);
        switch (progressDTO.getAction()) {
            case "paid" -> {
                // 付款只能将待付款订单首次推进到处理中；已存在付款时间时禁止重复确认。
                if (OrderStatus.fromCode(order.getOrderStatus()) != OrderStatus.WAIT_PAY || order.getPaidAt() != null) {
                    throw new ServiceException("当前配件订单不能重复确认付款");
                }
                // 将读取时的状态和空时间一并写入 WHERE，防止并发请求重复确认付款。
                update.eq(DistAccessoryOrder::getOrderStatus, OrderStatus.WAIT_PAY.getCode())
                    .isNull(DistAccessoryOrder::getPaidAt)
                    .set(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                    .set(DistAccessoryOrder::getPaidAt, now);
            }
            case "shipped" -> {
                // 发货不改变订单主状态，只有已付款且未记录发货时间的处理中订单允许执行。
                if (OrderStatus.fromCode(order.getOrderStatus()) != OrderStatus.CHARGING
                    || order.getPaidAt() == null || order.getShippedAt() != null || order.getTechnicianId() == null) {
                    throw new ServiceException("配件订单须付款后才能确认发货");
                }
                update.eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                    .isNotNull(DistAccessoryOrder::getPaidAt)
                    .isNull(DistAccessoryOrder::getShippedAt)
                    .set(DistAccessoryOrder::getShippedAt, now);
            }
            case "installed" -> {
                // 安装是可选履约节点，但一旦记录不可覆盖，且必须发生在实际发货之后。
                if (OrderStatus.fromCode(order.getOrderStatus()) != OrderStatus.CHARGING
                    || order.getShippedAt() == null || order.getInstalledAt() != null || order.getTechnicianId() == null) {
                    throw new ServiceException("配件订单须发货后才能确认安装");
                }
                update.eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                    .isNotNull(DistAccessoryOrder::getShippedAt)
                    .isNull(DistAccessoryOrder::getInstalledAt)
                    .set(DistAccessoryOrder::getInstalledAt, now);
            }
            case "completed" -> {
                // 完成以发货为最低前置条件；是否安装由订单实际履约方式决定，不强制要求安装时间。
                if (OrderStatus.fromCode(order.getOrderStatus()) != OrderStatus.CHARGING
                    || order.getShippedAt() == null || order.getCompletedAt() != null || order.getTechnicianId() == null) {
                    throw new ServiceException("配件订单须发货后才能确认完成");
                }
                update.eq(DistAccessoryOrder::getOrderStatus, OrderStatus.CHARGING.getCode())
                    .isNotNull(DistAccessoryOrder::getShippedAt)
                    .isNull(DistAccessoryOrder::getCompletedAt)
                    .set(DistAccessoryOrder::getOrderStatus, OrderStatus.COMPLETED.getCode())
                    .set(DistAccessoryOrder::getCompletedAt, now);
            }
            default -> throw new ServiceException("进度动作不合法");
        }
        // 条件更新失败表示数据已被其他请求推进，不能继续基于过期快照写入。
        if (accessoryOrderMapper.update(null, update) != 1) {
            throw new ServiceException("配件订单状态已变化，请刷新后重试");
        }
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
                .orderByDesc(CarOrder::getCreateTime));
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
                .orderByDesc(DistAccessoryOrder::getCreateTime));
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
        return toAccessoryOrderVO(order, items, order.getDeliveryMethod(),
            customer == null ? null : displayName(customer),
            customer == null ? null : customer.getPhone(),
            customer == null ? null : customer.getAvatar());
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
//    public void cancelAccessoryOrderForStore(Long storeUserId, Long orderId) {
//        DistUser storeUser = requireStoreUser(storeUserId);
//        int updated = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
//            .eq(DistAccessoryOrder::getId, orderId)
//            .eq(DistAccessoryOrder::getStoreId, storeUser.getStoreId())
//            .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.WAIT_PAY.getCode())
//            .set(DistAccessoryOrder::getOrderStatus, OrderStatus.CANCELED.getCode()));
//        if (updated != 1) {
//            throw new ServiceException("配件订单不存在、不属于当前门店或当前状态不可取消");
//        }
//    }

    /** 门店端仅可取消本门店尚未付款的配件订单，使用状态条件避免并发下误取消已付款订单。 */
    @Transactional(rollbackFor = Exception.class)
    public void cancelAccessoryOrderForStore(Long storeUserId, Long orderId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        int updated = accessoryOrderMapper.update(null, new LambdaUpdateWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getId, orderId)
            .eq(DistAccessoryOrder::getStoreId, storeUser.getStoreId())
            .eq(DistAccessoryOrder::getOrderStatus, OrderStatus.WAIT_PAY.getCode())
            .set(DistAccessoryOrder::getOrderStatus, OrderStatus.CANCELED.getCode())
            .set(DistAccessoryOrder::getCanceledAt, LocalDateTime.now())
            .set(DistAccessoryOrder::getCancelReason, "门店取消订单"));
        if (updated != 1) {
            throw new ServiceException("配件订单不存在、不属于当前门店或当前状态不可取消");
        }
        List<DistAccessoryOrderItem> items = accessoryOrderItemMapper.selectList(
            new LambdaQueryWrapper<DistAccessoryOrderItem>().eq(DistAccessoryOrderItem::getOrderId, orderId));
        for (DistAccessoryOrderItem item : items) {
            if (item.getAccessoryId() == null || item.getQuantity() == null || item.getQuantity() < 1
                || accessoryMapper.increaseStock(item.getAccessoryId(), item.getQuantity()) != 1) {
                throw new ServiceException("订单商品不存在，无法归还库存");
            }
        }
    }

    private DistUser requireSalesmanStore(Long salesmanId) {
        DistUser salesman = distUserService.getById(salesmanId);
        if (salesman == null || salesman.getStoreId() == null || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus())) {
            throw new ServiceException("当前业务员未绑定有效门店，不能查看门店订单");
        }
        DistStore store = distStoreService.getById(salesman.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
        return salesman;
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
            .deliveryMethod(deliveryMethod)
            .customerName(customerName).customerPhone(customerPhone).customerAvatar(customerAvatar)
            .items(items == null ? Collections.emptyList() : items).build();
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
