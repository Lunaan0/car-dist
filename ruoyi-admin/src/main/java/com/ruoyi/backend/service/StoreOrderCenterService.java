package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.SalesmanAfterSaleCustomerRaw;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;
import com.ruoyi.backend.entity.vo.StoreServiceOrderDetailRaw;
import com.ruoyi.backend.entity.vo.StoreServiceTechnicianRaw;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderProgressMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 门店订单中心跨业务查询服务。
 *
 * <p>购车和配件订单由 {@link SalesmanOrderService} 复用既有门店查询实现。本服务仅承接售后、上门和救援：
 * 售后工单通过关联购车订单的门店归属隔离；上门和救援订单以派单时固化的门店快照隔离。
 * 历史无快照订单不在门店端展示，避免用技师当前归属反推历史订单导致跨门店读取。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreOrderCenterService {

    private final DistAfterSaleCaseMapper afterSaleCaseMapper;
    private final DistAfterSaleCaseEventMapper afterSaleCaseEventMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistMaintenanceOrderItemMapper maintenanceOrderItemMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistRescueOrderProgressMapper rescueOrderProgressMapper;
    private final DistServiceTechnicianMapper technicianMapper;
    private final DistOrderMapper carOrderMapper;
    private final CarOrderInfoMapper carOrderInfoMapper;
    private final DistUserMapper userMapper;
    private final IDistStoreService storeService;
    private final JdbcTemplate jdbcTemplate;

    public IPage<AfterSaleCaseVO> listAfterSaleCases(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        Long storeId = requireStoreId(storeUserId);
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> carOrderIds = carOrderIdsInStore(storeId);
        if (carOrderIds.isEmpty()) {
            return emptyPage(query);
        }
        // 提前 trim 避免 Java 参数评估顺序导致 NPE：.eq() 的第三个参数会在条件判断前被求值。
        String orderStatus = StringUtils.hasText(query.getOrderStatus()) ? query.getOrderStatus().trim() : null;
        String keyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().trim() : null;
        Set<Long> matchedCustomerIds = findCustomerIds(keyword);
        Set<Long> matchedCarOrderIds = matchedCarOrderIdsInStore(storeId, keyword, matchedCustomerIds);
        Page<DistAfterSaleCase> page = afterSaleCaseMapper.selectPage(page(query), new LambdaQueryWrapper<DistAfterSaleCase>()
            .in(DistAfterSaleCase::getCarOrderId, carOrderIds)
            .eq(orderStatus != null, DistAfterSaleCase::getCaseStatus, orderStatus)
            .and(keyword != null, wrapper -> {
                wrapper.like(DistAfterSaleCase::getCaseNo, keyword)
                    .or().like(DistAfterSaleCase::getTitle, keyword)
                    .or().like(DistAfterSaleCase::getContent, keyword);
                if (!matchedCustomerIds.isEmpty()) {
                    wrapper.or().in(DistAfterSaleCase::getUserId, matchedCustomerIds);
                }
                if (!matchedCarOrderIds.isEmpty()) {
                    wrapper.or().in(DistAfterSaleCase::getCarOrderId, matchedCarOrderIds);
                }
            })
            .orderByDesc(DistAfterSaleCase::getUpdateTime));
        Map<Long, DistUser> users = userMap(page.getRecords().stream().map(DistAfterSaleCase::getUserId).collect(Collectors.toSet()));
        return page.convert(item -> toAfterSaleCaseVO(item, users.get(item.getUserId())));
    }

    public IPage<ServiceOrderVO> listRescueOrders(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Long storeId = requireStoreId(storeUserId);
        if (!hasStoreSnapshotColumn("dist_rescue_order")) {
            return emptyPage(query);
        }
        // 提前 trim 避免 Java 参数评估顺序导致 NPE
        String orderStatus = StringUtils.hasText(query.getOrderStatus()) ? query.getOrderStatus().trim() : null;
        String keyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().trim() : null;
        Set<Long> matchedCustomerIds = findCustomerIds(keyword);
        return rescueOrderMapper.selectPage(page(query), new LambdaQueryWrapper<DistRescueOrder>()
            .eq(DistRescueOrder::getStoreId, storeId)
            .eq(orderStatus != null, DistRescueOrder::getOrderStatus, orderStatus)
            .and(keyword != null, wrapper -> {
                wrapper.like(DistRescueOrder::getOrderNo, keyword)
                    .or().like(DistRescueOrder::getContactName, keyword)
                    .or().like(DistRescueOrder::getContactPhone, keyword)
                    .or().like(DistRescueOrder::getServiceName, keyword)
                    .or().like(DistRescueOrder::getFullAddress, keyword)
                    .or().like(DistRescueOrder::getFaultDesc, keyword);
                if (!matchedCustomerIds.isEmpty()) {
                    wrapper.or().in(DistRescueOrder::getUserId, matchedCustomerIds);
                }
            })
            .orderByDesc(DistRescueOrder::getCreateTime)).convert(this::toRescueVO);
    }

    /**
     * 查询门店可见的救援工单及其原始进度、客户和技师记录。
     *
     * <p>救援订单按已指派技师归属门店。查询详情时复用列表相同的归属规则，避免用户通过
     * 直接传入订单 ID 绕过列表过滤读取其他门店工单。</p>
     */
    public StoreServiceOrderDetailRaw getRescueOrderDetail(Long storeUserId, Long orderId) {
        requireStoreSnapshotColumn("dist_rescue_order");
        DistRescueOrder order = rescueOrderMapper.selectById(orderId);
        requireServiceOrderInStore(storeUserId, order == null ? null : order.getStoreId(), "救援工单");

        StoreServiceOrderDetailRaw result = new StoreServiceOrderDetailRaw();
        result.setRescueOrder(order);
        result.setRescueOrderProgresses(rescueOrderProgressMapper.selectList(new LambdaQueryWrapper<DistRescueOrderProgress>()
            .eq(DistRescueOrderProgress::getOrderId, orderId)
            .orderByAsc(DistRescueOrderProgress::getId)));
        result.setCustomer(toCustomerRaw(order.getUserId()));
        result.setTechnician(toTechnicianRaw(order.getTechnicianId()));
        return result;
    }

    /**
     * 查询门店归属购车订单下的售后案件及其原始关联记录。
     *
     * <p>售后案件以购车订单的 storeId 确认门店归属；关联执行单仅按案件中已经保存的类型和
     * 主键读取，不根据案件类型或客户信息推测缺失的服务订单。</p>
     */
    public StoreServiceOrderDetailRaw getAfterSaleCaseDetail(Long storeUserId, Long caseId) {
        Long storeId = requireStoreId(storeUserId);
        DistAfterSaleCase afterSaleCase = afterSaleCaseMapper.selectById(caseId);
        CarOrder carOrder = afterSaleCase == null || afterSaleCase.getCarOrderId() == null
            ? null : carOrderMapper.selectById(afterSaleCase.getCarOrderId());
        if (afterSaleCase == null || carOrder == null || !java.util.Objects.equals(carOrder.getStoreId(), storeId)) {
            throw new ServiceException("售后工单不存在或不属于当前门店");
        }

        StoreServiceOrderDetailRaw result = new StoreServiceOrderDetailRaw();
        result.setAfterSaleCase(afterSaleCase);
        result.setAfterSaleCaseEvents(afterSaleCaseEventMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCaseEvent>()
            .eq(DistAfterSaleCaseEvent::getCaseId, caseId)
            .orderByAsc(DistAfterSaleCaseEvent::getId)));
        result.setCarOrder(carOrder);
        result.setCarOrderInfo(carOrderInfoMapper.selectById(carOrder.getId()));
        Long customerId = carOrder.getCustomerUserId() == null ? carOrder.getUserId() : carOrder.getCustomerUserId();
        result.setCustomer(toCustomerRaw(customerId));
        populateAfterSaleSourceOrder(result, afterSaleCase);
        return result;
    }

    private Long requireStoreId(Long storeUserId) {
        DistUser storeUser = userMapper.selectById(storeUserId);
        if (storeUser == null || storeUser.getStoreId() == null || storeUser.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(storeUser.getStatus())) {
            throw new ServiceException("当前账号不是有效门店账号，不能查看门店订单");
        }
        DistStore store = storeService.getById(storeUser.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
        return storeUser.getStoreId();
    }

    /**
     * 校验服务工单的派单门店快照是否属于当前有效门店。
     *
     * <p>未派单和历史无快照订单均不对任何门店开放。这一保守策略牺牲了未迁移历史数据的可见性，
     * 但不会把技师转店后的历史订单泄露给新门店。</p>
     */
    private void requireServiceOrderInStore(Long storeUserId, Long orderStoreId, String orderType) {
        Long storeId = requireStoreId(storeUserId);
        // 历史订单没有快照时宁可暂不暴露，也不能按技师当前门店归属推断，以免转店造成跨门店泄露。
        if (!java.util.Objects.equals(orderStoreId, storeId)) {
            throw new ServiceException(orderType + "不存在或不属于当前门店");
        }
    }

    /**
     * 兼容应用代码先于数据库迁移发布的短暂窗口。
     *
     * <p>缺少快照列时绝不能回退为技师当前门店过滤，否则技师转店会造成历史工单跨门店泄露。
     * 列表改为安全空结果，详情则给出明确的迁移提示；迁移执行后无需重启即可自动恢复正常查询。</p>
     */
    private boolean hasStoreSnapshotColumn(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = 'store_id'",
            Integer.class, tableName);
        return count != null && count > 0;
    }

    private void requireStoreSnapshotColumn(String tableName) {
        if (!hasStoreSnapshotColumn(tableName)) {
            throw new ServiceException("服务订单数据正在升级，请完成门店快照字段迁移后重试");
        }
    }

    /**
     * 按售后案件保存的来源类型读取执行订单。来源为空、主键为空或类型不受支持时均保持为空，
     * 由前端按原始案件字段处理，避免将不相关的服务订单误挂到当前案件。
     */
    private void populateAfterSaleSourceOrder(StoreServiceOrderDetailRaw result, DistAfterSaleCase afterSaleCase) {
        if (afterSaleCase.getSourceOrderId() == null || !StringUtils.hasText(afterSaleCase.getSourceOrderType())) {
            return;
        }
        String sourceType = afterSaleCase.getSourceOrderType().trim();
        if ("maintenance".equalsIgnoreCase(sourceType)) {
            // 数据库尚未迁移时，实体查询会把 store_id 加入 SQL；保留售后主单，避免返回 SQL 异常。
            if (!hasStoreSnapshotColumn("dist_maintenance_order")) {
                return;
            }
            DistMaintenanceOrder maintenanceOrder = maintenanceOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            result.setMaintenanceOrder(maintenanceOrder);
            if (maintenanceOrder != null) {
                result.setMaintenanceOrderItems(maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
                    .eq(DistMaintenanceOrderItem::getOrderId, maintenanceOrder.getId())
                    .orderByAsc(DistMaintenanceOrderItem::getId)));
                assertFulfillmentOrderCustomer(afterSaleCase, result.getCustomer() == null ? null : result.getCustomer().getId(),
                    maintenanceOrder.getUserId());
                result.setTechnician(toTechnicianRaw(maintenanceOrder.getTechnicianId()));
            }
            return;
        }
        if ("rescue".equalsIgnoreCase(sourceType)) {
            // 与上门服务保持相同兼容策略，迁移完成后会自动恢复关联履约单原始数据。
            if (!hasStoreSnapshotColumn("dist_rescue_order")) {
                return;
            }
            DistRescueOrder rescueOrder = rescueOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            result.setRescueOrder(rescueOrder);
            if (rescueOrder != null) {
                result.setRescueOrderProgresses(rescueOrderProgressMapper.selectList(new LambdaQueryWrapper<DistRescueOrderProgress>()
                    .eq(DistRescueOrderProgress::getOrderId, rescueOrder.getId())
                    .orderByAsc(DistRescueOrderProgress::getId)));
                assertFulfillmentOrderCustomer(afterSaleCase, result.getCustomer() == null ? null : result.getCustomer().getId(),
                    rescueOrder.getUserId());
                result.setTechnician(toTechnicianRaw(rescueOrder.getTechnicianId()));
            }
        }
    }

    /** 只返回详情页确有业务用途的客户原始字段，避免暴露用户认证和推广数据。 */
    private SalesmanAfterSaleCustomerRaw toCustomerRaw(Long customerId) {
        DistUser customer = customerId == null ? null : userMapper.selectById(customerId);
        if (customer == null) {
            return null;
        }
        SalesmanAfterSaleCustomerRaw result = new SalesmanAfterSaleCustomerRaw();
        result.setId(customer.getId());
        result.setUsername(customer.getUsername());
        result.setRealName(customer.getRealName());
        result.setPhone(customer.getPhone());
        result.setAvatar(customer.getAvatar());
        return result;
    }

    /** 关联履约单存在且客户不一致时拒绝响应，避免脏关联泄露其他客户的地址和服务记录。 */
    private void assertFulfillmentOrderCustomer(DistAfterSaleCase afterSaleCase, Long orderCustomerId,
                                                Long fulfillmentCustomerId) {
        Long caseCustomerId = afterSaleCase.getUserId() == null ? orderCustomerId : afterSaleCase.getUserId();
        if (fulfillmentCustomerId != null && caseCustomerId != null && !fulfillmentCustomerId.equals(caseCustomerId)) {
            throw new ServiceException("售后工单关联的履约订单不属于当前客户");
        }
    }

    /** 订单详情只返回页面实际使用的技师原始业务字段，审核和证书信息继续保留在后台档案接口。 */
    private StoreServiceTechnicianRaw toTechnicianRaw(Long technicianId) {
        DistServiceTechnician source = technicianId == null ? null : technicianMapper.selectById(technicianId);
        if (source == null || !"0".equals(source.getDelFlag())) {
            return null;
        }
        StoreServiceTechnicianRaw result = new StoreServiceTechnicianRaw();
        result.setId(source.getId());
        result.setUserId(source.getUserId());
        result.setName(source.getName());
        result.setPhone(source.getPhone());
        result.setAvatar(source.getAvatar());
        result.setServiceTypes(source.getServiceTypes());
        result.setServiceArea(source.getServiceArea());
        result.setSkillSummary(source.getSkillSummary());
        result.setRating(source.getRating());
        result.setServiceCount(source.getServiceCount());
        result.setRescueCount(source.getRescueCount());
        result.setMaintenanceCount(source.getMaintenanceCount());
        return result;
    }

    private Set<Long> carOrderIdsInStore(Long storeId) {
        return carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>().select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId))
            .stream().map(CarOrder::getId).collect(Collectors.toSet());
    }


    /**
     * 门店订单中心的搜索框会在多个服务类页签之间复用，因此这里统一把客户姓名、登录名和手机号
     * 解析成用户 ID，后续各类工单只需要按用户 ID 过滤即可，避免每个接口都重复维护客户搜索口径。
     */
    private Set<Long> findCustomerIds(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return Collections.emptySet();
        }
        String value = keyword.trim();
        return userMapper.selectList(new LambdaQueryWrapper<DistUser>().select(DistUser::getId)
                .and(wrapper -> wrapper.like(DistUser::getRealName, value)
                    .or().like(DistUser::getUsername, value)
                    .or().like(DistUser::getPhone, value)))
            .stream().map(DistUser::getId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
    }

    /**
     * 售后工单与购车订单存在直接关联关系，所以门店在售后页签输入订单号、客户信息或 VIN 时，
     * 需要先定位到门店内匹配的购车订单，再用这些订单 ID 反查售后工单，保证搜索结果与门店归属一致。
     */
    private Set<Long> matchedCarOrderIdsInStore(Long storeId, String keyword, Set<Long> matchedCustomerIds) {
        if (!StringUtils.hasText(keyword)) {
            return Collections.emptySet();
        }
        String value = keyword.trim();
        Set<Long> matchedOrderIds = new HashSet<>(carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId)
                .and(wrapper -> {
                    wrapper.like(CarOrder::getOrderNo, value);
                    if (!matchedCustomerIds.isEmpty()) {
                        wrapper.or().in(CarOrder::getCustomerUserId, matchedCustomerIds)
                            .or().in(CarOrder::getUserId, matchedCustomerIds);
                    }
                }))
            .stream().map(CarOrder::getId).collect(Collectors.toSet()));
        Set<Long> vinMatchedOrderIds = carOrderInfoMapper.selectList(new LambdaQueryWrapper<CarOrderInfo>()
                .select(CarOrderInfo::getOrderId)
                .like(CarOrderInfo::getVin, value))
            .stream().map(CarOrderInfo::getOrderId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (vinMatchedOrderIds.isEmpty()) {
            return matchedOrderIds;
        }
        matchedOrderIds.addAll(carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>()
                .select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId)
                .in(CarOrder::getId, vinMatchedOrderIds))
            .stream().map(CarOrder::getId).collect(Collectors.toSet()));
        return matchedOrderIds;
    }

    private Map<Long, DistUser> userMap(Set<Long> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(DistUser::getId, Function.identity()));
    }

    private StoreServiceOrderQueryDTO normalize(StoreServiceOrderQueryDTO queryDTO) {
        return queryDTO == null ? new StoreServiceOrderQueryDTO() : queryDTO;
    }

    private <T> Page<T> page(StoreServiceOrderQueryDTO query) {
        return new Page<>(PageUtils.normalizePageNum(query.getPageNum()), PageUtils.normalizePageSize(query.getPageSize(), 10, 50));
    }

    private <T> IPage<T> emptyPage(StoreServiceOrderQueryDTO query) {
        return new Page<T>(PageUtils.normalizePageNum(query.getPageNum()), PageUtils.normalizePageSize(query.getPageSize(), 10, 50));
    }

    private AfterSaleCaseVO toAfterSaleCaseVO(DistAfterSaleCase source, DistUser user) {
        AfterSaleCaseVO result = new AfterSaleCaseVO();
        result.setId(source.getId()); result.setCaseNo(source.getCaseNo()); result.setCaseType(source.getCaseType());
        result.setSourceOrderType(source.getSourceOrderType()); result.setSourceOrderId(source.getSourceOrderId());
        result.setCarOrderId(source.getCarOrderId()); result.setUserId(source.getUserId()); result.setTitle(source.getTitle());
        result.setContent(source.getContent()); result.setPriority(source.getPriority()); result.setCaseStatus(source.getCaseStatus());
        result.setHandlerSysUserId(source.getHandlerSysUserId()); result.setHandlerName(source.getHandlerName());
        result.setSlaDueTime(source.getSlaDueTime()); result.setClosedTime(source.getClosedTime());
        // 售后 VO 沿用售后领域的 LocalDateTime，而 BaseEntity 的审计时间为 Date；此处只转换类型，不做展示格式化。
        result.setCreateTime(toLocalDateTime(source.getCreateTime()));
        result.setCustomerName(user == null ? null : StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
        return result;
    }

    private ServiceOrderVO toRescueVO(DistRescueOrder source) {
        return serviceOrder(source.getId(), "rescue", source.getOrderNo(), source.getUserId(), source.getOrderStatus(), null,
            source.getTotalAmount(), source.getCreateTime(), source.getContactName(), source.getContactPhone(),
            source.getServiceName() + " / " + source.getFullAddress());
    }

    private ServiceOrderVO serviceOrder(Long id, String type, String orderNo, Long userId, String orderStatus, String payStatus,
                                        java.math.BigDecimal amount, Date createTime, String contactName, String contactPhone, String summary) {
        ServiceOrderVO result = new ServiceOrderVO();
        result.setId(id); result.setOrderType(type); result.setOrderNo(orderNo); result.setUserId(userId);
        result.setOrderStatus(orderStatus); result.setPayStatus(payStatus); result.setTotalAmount(amount); result.setCreateTime(createTime);
        result.setContactName(contactName); result.setContactPhone(contactPhone); result.setSummary(summary);
        return result;
    }

    private LocalDateTime toLocalDateTime(Date value) {
        return value == null ? null : LocalDateTime.ofInstant(value.toInstant(), ZoneId.systemDefault());
    }
}
