package com.ruoyi.backend.service;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistAfterSaleCaseEvent;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistOwnerSalesmanAttribution;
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
import com.ruoyi.backend.entity.vo.ServiceTechnicianPerformanceVO;
import com.ruoyi.backend.entity.vo.StoreMaintenanceWorkOrderExportVO;
import com.ruoyi.backend.entity.vo.StoreRescueWorkOrderExportVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianCandidateVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistAfterSaleCaseEventMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderProgressMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.mapper.DistMessageNotifyLogMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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

    private static final Logger log = LoggerFactory.getLogger(StoreOrderCenterService.class);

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
    private final IDistMaintenanceOrderService maintenanceOrderService;
    private final IDistRescueOrderService rescueOrderService;
    private final TechnicianOrderService technicianOrderService;
    /** 保留历史构造器兼容；通知写入由 Outbox 负责。 */
    private final DistMessageNotifyService messageNotifyService;
    private final DistMessageNotifyLogMapper messageNotifyLogMapper;
    private final DistOwnerSalesmanAttributionMapper ownerSalesmanAttributionMapper;
    private final JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private DistAccessoryOrderMapper accessoryOrderMapper;

    @Autowired(required = false)
    private BusinessOutboxService outboxService;

    public IPage<AfterSaleCaseVO> listAfterSaleCases(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        Long storeId = requireStoreId(storeUserId);
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> carOrderIds = carOrderIdsInStore(storeId);
        Set<Long> maintenanceOrderIds = maintenanceOrderIdsInStore(storeId);
        Set<Long> rescueOrderIds = rescueOrderIdsInStore(storeId);
        if (carOrderIds.isEmpty() && maintenanceOrderIds.isEmpty() && rescueOrderIds.isEmpty()) {
            return emptyPage(query);
        }
        // 提前 trim 避免 Java 参数评估顺序导致 NPE：.eq() 的第三个参数会在条件判断前被求值。
        String orderStatus = StringUtils.hasText(query.getOrderStatus()) ? query.getOrderStatus().trim() : null;
        String keyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().trim() : null;
        Set<Long> matchedCustomerIds = findCustomerIds(keyword);
        Set<Long> matchedCarOrderIds = matchedCarOrderIdsInStore(storeId, keyword, matchedCustomerIds);
        Page<DistAfterSaleCase> page = afterSaleCaseMapper.selectPage(page(query), new LambdaQueryWrapper<DistAfterSaleCase>()
            // 售后收益可能来自保养、救援等履约单。历史上只按购车订单 store_id 过滤，会让
            // 已在本店履约并已产生收益的售后案件从订单中心消失。履约单的 store_id 是派单时
            // 固化的归属快照，因此可安全作为与购车订单并列的可见性依据，不依赖可变的人员归属。
            .and(wrapper -> appendAfterSaleStoreScope(wrapper, carOrderIds, maintenanceOrderIds, rescueOrderIds))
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

    /**
     * 查询门店售后订单时，保养履约单本身也属于售后订单，不应以是否已创建投诉/售后案件作为前提。
     * 订单归属以“下单用户 -> 负责业务员 -> 业务员所属门店”的长期归属关系为准。
     * 不以收益台账、订单快照或技术人员当前归属反推，避免因结算时点、历史数据缺列或人员转店导致
     * 门店端漏单；归属表保存了业务员所在门店的业务快照，正好符合门店订单中心的可见性口径。
     */
    public IPage<AfterSaleCaseVO> listAfterSaleOrders(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        Long storeId = requireStoreId(storeUserId);
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> ownerUserIds = ownerUserIdsAttributedToStore(storeId);
        if (ownerUserIds.isEmpty()) {
            return emptyPage(query);
        }
        String keyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().trim() : null;
        String orderStatus = StringUtils.hasText(query.getOrderStatus()) ? query.getOrderStatus().trim() : null;
        Set<Long> matchedCustomerIds = findCustomerIds(keyword);
        Page<DistMaintenanceOrder> maintenancePage = maintenanceOrderMapper.selectPage(page(query),
            new LambdaQueryWrapper<DistMaintenanceOrder>()
                .in(DistMaintenanceOrder::getUserId, ownerUserIds)
                .eq(orderStatus != null, DistMaintenanceOrder::getOrderStatus, orderStatus)
                .and(keyword != null, wrapper -> {
                    wrapper.like(DistMaintenanceOrder::getOrderNo, keyword)
                        .or().like(DistMaintenanceOrder::getContactName, keyword)
                        .or().like(DistMaintenanceOrder::getContactPhone, keyword);
                    if (!matchedCustomerIds.isEmpty()) {
                        wrapper.or().in(DistMaintenanceOrder::getUserId, matchedCustomerIds);
                    }
                })
                .orderByDesc(DistMaintenanceOrder::getCreateTime)
                .orderByDesc(DistMaintenanceOrder::getId));
        Map<Long, DistUser> users = userMap(maintenancePage.getRecords().stream()
            .map(DistMaintenanceOrder::getUserId).collect(Collectors.toSet()));
        return maintenancePage.convert(item -> toMaintenanceAfterSaleVO(item, users.get(item.getUserId())));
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
            .orderByDesc(DistRescueOrder::getCreateTime)
            .orderByDesc(DistRescueOrder::getId)).convert(this::toRescueVO);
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
        if ("4".equals(order.getOrderStatus())) {
            result.setCancelReason(order.getCancelReason());
        }
        result.setRescueOrderProgresses(rescueOrderProgressMapper.selectList(new LambdaQueryWrapper<DistRescueOrderProgress>()
            .eq(DistRescueOrderProgress::getOrderId, orderId)
            .orderByAsc(DistRescueOrderProgress::getId)));
        result.setCustomer(toCustomerRaw(order.getUserId()));
        result.setTechnician(toTechnicianRaw(order.getTechnicianId()));
        return result;
    }

    /**
     * Returns technicians that can receive a waiting rescue order visible to the current store.
     * The dispatch candidate list uses the same service-type and skill rules as the final assignment.
     */
    public List<ServiceTechnicianCandidateVO> listRescueTechnicianCandidates(Long storeUserId, Long orderId) {
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        assertRescueOrderAssignable(order);
        return technicianOrderService.listCandidates("rescue", orderId);
    }

    /**
     * Assigns a technician while the rescue order remains pending and unclaimed.
     * The central dispatch service repeats the status and technician checks in its conditional update,
     * preventing a concurrent independent claim from being overwritten.
     */
    public void assignRescueTechnician(Long storeUserId, Long orderId, Long technicianId) {
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        assertRescueOrderAssignable(order);
        technicianOrderService.assign("rescue", orderId, technicianId);
    }

    /** 门店按后台同一状态机推进救援工单，仅推进一个节点。 */
    public void advanceRescueOrder(Long storeUserId, Long orderId, String expectedStatus) {
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        if (!StringUtils.hasText(expectedStatus) || !expectedStatus.equals(order.getOrderStatus())) {
            throw new ServiceException("救援订单状态已变化，请刷新后重试");
        }
        if ("0".equals(order.getOrderStatus())) {
            throw new ServiceException(order.getTechnicianId() == null
                ? "请先为救援订单指派接单技师" : "请等待技师确认接单");
        }
        String targetStatus = "1".equals(order.getOrderStatus()) ? "2" : "2".equals(order.getOrderStatus()) ? "3" : "unknown";
        String operationId = UUID.randomUUID().toString();
        try {
            log.info("门店救援工单状态推进请求 operationId={} orderId={} orderNo={} operatorId={} fromStatus={} targetStatus={} endpoint=store-next-status",
                operationId, orderId, order.getOrderNo(), storeUserId, order.getOrderStatus(), targetStatus);
            rescueOrderService.advanceFromStore(orderId, order.getOrderStatus(), storeUserId, "门店操作");
            log.info("门店救援工单状态推进成功 operationId={} orderId={} fromStatus={} targetStatus={}",
                operationId, orderId, order.getOrderStatus(), targetStatus);
        } catch (RuntimeException error) {
            log.warn("门店救援工单状态推进失败 operationId={} orderId={} fromStatus={} targetStatus={} reason={}",
                operationId, orderId, order.getOrderStatus(), targetStatus, error.getMessage());
            throw error;
        }
    }

    /** 门店提醒已指派但尚未确认接单的救援技师；提醒本身不改变订单状态。 */
    @Transactional(rollbackFor = Exception.class)
    public void remindRescueTechnician(Long storeUserId, Long orderId) {
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        remindTechnician(order.getOrderStatus(), order.getTechnicianId(), order.getOrderNo(),
            orderId, order.getStoreId(), "rescue", "道路救援");
    }

    /** 门店取消救援工单时必须仍为待确认且没有技师，具体原子校验由订单服务完成。 */
    public void cancelRescueOrder(Long storeUserId, Long orderId, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("取消原因不能为空");
        }
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        if (!"0".equals(order.getOrderStatus()) || order.getTechnicianId() != null) {
            throw new ServiceException("技师接单后不能取消救援工单");
        }
        rescueOrderService.cancelFromStore(orderId, reason.trim());
    }

    /** Builds the current store's one-row rescue work-order export. */
    public List<StoreRescueWorkOrderExportVO> listRescueWorkOrderExport(Long storeUserId, Long orderId) {
        DistRescueOrder order = requireRescueOrderInStore(storeUserId, orderId);
        DistStore store = storeService.getById(order.getStoreId());
        DistServiceTechnician technician = order.getTechnicianId() == null ? null : technicianMapper.selectById(order.getTechnicianId());
        DistUser customer = order.getUserId() == null ? null : userMapper.selectById(order.getUserId());
        String customerName = customer == null ? order.getContactName()
            : StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername();
        String contactPhone = StringUtils.hasText(order.getContactPhone()) ? order.getContactPhone()
            : customer == null ? null : customer.getPhone();
        return List.of(new StoreRescueWorkOrderExportVO(
            order.getOrderNo(), rescueStatusText(order.getOrderStatus()), payStatusText(order.getPayStatus()),
            customerName, contactPhone, store == null ? null : store.getStoreName(), order.getServiceName(),
            order.getFaultDesc(), order.getFullAddress(), technician == null ? "待分配" : technician.getName(),
            order.getEstimatedArrivalMin(), (order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount()).toPlainString(),
            formatDateTime(order.getCreateTime()), formatDateTime(order.getFinishTime()), order.getCompletionRemark()));
    }

    private DistRescueOrder requireRescueOrderInStore(Long storeUserId, Long orderId) {
        requireStoreSnapshotColumn("dist_rescue_order");
        DistRescueOrder order = rescueOrderMapper.selectById(orderId);
        requireServiceOrderInStore(storeUserId, order == null ? null : order.getStoreId(), "救援工单");
        return order;
    }

    private void assertRescueOrderAssignable(DistRescueOrder order) {
        if (!"0".equals(order.getOrderStatus()) || order.getTechnicianId() != null) {
            throw new ServiceException("该救援工单已被接单或状态已变化，不能再指派技师");
        }
    }

    private String rescueStatusText(String value) {
        return switch (value == null ? "" : value) {
            case "0" -> "待确认";
            case "1" -> "赶来中";
            case "2" -> "救援中";
            case "3" -> "已完成";
            case "4" -> "已取消";
            default -> value;
        };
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
        if (afterSaleCase == null || !isAfterSaleCaseInStore(afterSaleCase, carOrder, storeId)) {
            throw new ServiceException("售后工单不存在或不属于当前门店");
        }

        StoreServiceOrderDetailRaw result = new StoreServiceOrderDetailRaw();
        result.setAfterSaleCase(afterSaleCase);
        result.setAfterSaleCaseEvents(afterSaleCaseEventMapper.selectList(new LambdaQueryWrapper<DistAfterSaleCaseEvent>()
            .eq(DistAfterSaleCaseEvent::getCaseId, caseId)
            .orderByAsc(DistAfterSaleCaseEvent::getId)));
        result.setCarOrder(carOrder);
        if (carOrder != null) {
            result.setCarOrderInfo(carOrderInfoMapper.selectById(carOrder.getId()));
        }
        // 履约来源单也允许形成售后案件。购车订单缺失时沿用案件客户，避免详情授权已通过却
        // 因展示附属信息空指针失败；来源单客户一致性仍由 populateAfterSaleSourceOrder 校验。
        Long customerId = carOrder == null ? afterSaleCase.getUserId()
            : carOrder.getCustomerUserId() == null ? carOrder.getUserId() : carOrder.getCustomerUserId();
        result.setCustomer(toCustomerRaw(customerId));
        populateAfterSaleSourceOrder(result, afterSaleCase);
        return result;
    }

    /**
     * 保养履约单未创建售后案件时，仍需能从门店售后订单中心进入详情。
     * 校验继续只使用派单快照 store_id，杜绝因技术人员转店导致历史订单跨店可见。
     */
    public StoreServiceOrderDetailRaw getMaintenanceAfterSaleOrderDetail(Long storeUserId, Long orderId) {
        Long storeId = requireStoreId(storeUserId);
        DistMaintenanceOrder maintenanceOrder = maintenanceOrderMapper.selectById(orderId);
        if (maintenanceOrder == null || !ownerUserIdsAttributedToStore(storeId).contains(maintenanceOrder.getUserId())) {
            throw new ServiceException("保养售后订单不存在或不属于当前门店");
        }
        StoreServiceOrderDetailRaw result = new StoreServiceOrderDetailRaw();
        result.setOrderType("maintenance");
        result.setMaintenanceOrder(maintenanceOrder);
        if ("4".equals(maintenanceOrder.getOrderStatus())) {
            // 维保表沿用 BaseEntity.remark 保存取消原因，统一映射为详情契约字段。
            result.setCancelReason(maintenanceOrder.getRemark());
        }
        // 历史保养订单可能尚未写入 store_id 快照；详情已按用户业务员归属通过鉴权时，
        // 使用当前归属门店作为展示门店，避免前端出现空白，同时不改变权限边界。
        DistStore store = storeService.getById(maintenanceOrder.getStoreId() == null ? storeId : maintenanceOrder.getStoreId());
        result.setStoreName(store == null ? null : store.getStoreName());
        result.setMaintenanceOrderItems(maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId)
            .orderByAsc(DistMaintenanceOrderItem::getId)));
        result.setCustomer(toCustomerRaw(maintenanceOrder.getUserId()));
        result.setTechnician(toTechnicianRaw(maintenanceOrder.getTechnicianId()));
        return result;
    }

    /**
     * Returns the technicians eligible to receive a current store's waiting maintenance order.
     * Candidate lookup and the final assignment both reuse the central dispatch service so audit,
     * availability and required-skill checks cannot drift between the two operations.
     */
    public List<ServiceTechnicianCandidateVO> listMaintenanceTechnicianCandidates(Long storeUserId, Long orderId) {
        Long storeId = requireStoreId(storeUserId);
        assertMaintenanceOrderAssignable(requireMaintenanceOrderInStore(storeId, orderId));
        return technicianOrderService.listCandidates("maintenance", orderId);
    }

    /**
     * Assigns a technician only while the order remains waiting and unclaimed.
     * The lower-level conditional update performs the same check again to protect this operation
     * from concurrent technician claims after the pre-check finishes.
     */
    public void assignMaintenanceTechnician(Long storeUserId, Long orderId, Long technicianId) {
        Long storeId = requireStoreId(storeUserId);
        assertMaintenanceOrderAssignable(requireMaintenanceOrderInStore(storeId, orderId));
        technicianOrderService.assign("maintenance", orderId, technicianId);
    }

    /** 门店按后台同一状态机推进保养工单，仅推进一个节点。 */
    public void advanceMaintenanceOrder(Long storeUserId, Long orderId, String expectedStatus) {
        Long storeId = requireStoreId(storeUserId);
        DistMaintenanceOrder order = requireMaintenanceOrderInStore(storeId, orderId);
        if (!StringUtils.hasText(expectedStatus) || !expectedStatus.equals(order.getOrderStatus())) {
            throw new ServiceException("维保订单状态已变化，请刷新后重试");
        }
        if ("0".equals(order.getOrderStatus())) {
            throw new ServiceException(order.getTechnicianId() == null
                ? "请先为维保订单指派接单技师" : "请等待技师确认接单");
        }
        String targetStatus = "1".equals(order.getOrderStatus()) ? "2" : "2".equals(order.getOrderStatus()) ? "3" : "unknown";
        String operationId = UUID.randomUUID().toString();
        try {
            log.info("门店保养工单状态推进请求 operationId={} orderId={} orderNo={} operatorId={} fromStatus={} targetStatus={} endpoint=store-next-status",
                operationId, orderId, order.getOrderNo(), storeUserId, order.getOrderStatus(), targetStatus);
            maintenanceOrderService.advanceFromStore(orderId, order.getOrderStatus());
            log.info("门店保养工单状态推进成功 operationId={} orderId={} fromStatus={} targetStatus={}",
                operationId, orderId, order.getOrderStatus(), targetStatus);
        } catch (RuntimeException error) {
            log.warn("门店保养工单状态推进失败 operationId={} orderId={} fromStatus={} targetStatus={} reason={}",
                operationId, orderId, order.getOrderStatus(), targetStatus, error.getMessage());
            throw error;
        }
    }

    /** 门店提醒已指派但尚未确认接单的保养技师；提醒本身不改变订单状态。 */
    @Transactional(rollbackFor = Exception.class)
    public void remindMaintenanceTechnician(Long storeUserId, Long orderId) {
        Long storeId = requireStoreId(storeUserId);
        DistMaintenanceOrder order = requireMaintenanceOrderInStore(storeId, orderId);
        remindTechnician(order.getOrderStatus(), order.getTechnicianId(), order.getOrderNo(),
            orderId, order.getStoreId() == null ? storeId : order.getStoreId(), "maintenance", "上门维保");
    }

    /** 门店提醒已指派但尚未确认接单的配件技师；配件状态 1 代表已付款待发货。 */
    @Transactional(rollbackFor = Exception.class)
    public void remindAccessoryTechnician(Long storeUserId, Long orderId) {
        if (accessoryOrderMapper == null) {
            throw new ServiceException("配件订单服务暂不可用");
        }
        Long storeId = requireStoreId(storeUserId);
        DistAccessoryOrder order = accessoryOrderMapper.selectById(orderId);
        if (order == null || !java.util.Objects.equals(order.getStoreId(), storeId)) {
            throw new ServiceException("配件订单不存在或不属于当前门店");
        }
        remindTechnician(String.valueOf(order.getOrderStatus()), order.getTechnicianId(), order.getOrderNo(),
            orderId, storeId, "accessory", "配件配送");
    }

    /**
     * 统一执行门店催办的归属、状态、技师账号和五分钟频控校验。
     * outId 使用五分钟时间桶，配合通知表唯一键吸收并发重复请求。
     */
    private void remindTechnician(String orderStatus, Long technicianId, String orderNo,
                                  Long orderId, Long storeId, String orderType, String orderName) {
        if (!"0".equals(orderStatus) && !("accessory".equals(orderType) && "1".equals(orderStatus))) {
            throw new ServiceException("技师已确认接单或订单状态已变化，请刷新后重试");
        }
        if (technicianId == null) {
            throw new ServiceException("请先为订单指派接单技师");
        }
        DistServiceTechnician technician = technicianMapper.selectById(technicianId);
        if (technician == null || !"0".equals(technician.getDelFlag()) || technician.getUserId() == null) {
            throw new ServiceException("已指派技师账号不可用，请重新刷新订单");
        }
        String prefix = "technician-order-reminder:" + orderType + ":" + orderId + ":" + technician.getUserId() + ":";
        if (messageNotifyLogMapper.countRecentByOutIdPrefix("technician_order_reminder",
            technician.getUserId(), prefix) > 0) {
            throw new ServiceException("提醒已发送，请 5 分钟后再试");
        }
        DistStore store = storeService.getById(storeId);
        String displayOrderNo = StringUtils.hasText(orderNo) ? orderNo : String.valueOf(orderId);
        String outId = prefix + (System.currentTimeMillis() / 300000L);
        if (outboxService == null) {
            // 催办接口返回成功必须意味着提醒事件已入 Outbox；否则门店会误以为技师已收到提醒。
            throw new ServiceException("提醒通知服务暂不可用，请稍后重试");
        }
        outboxService.appendPersonalSceneTemplatePublish("service_order", orderId, "technician_order_reminder",
            technician.getUserId(), outId, Map.of(
                "storeName", store == null || !StringUtils.hasText(store.getStoreName()) ? "当前门店" : store.getStoreName(),
                "orderType", orderName,
                "orderNo", displayOrderNo), "service_order", orderId);
    }

    /** 门店取消保养工单时必须仍为待接单且没有技师，具体原子校验由订单服务完成。 */
    public void cancelMaintenanceOrder(Long storeUserId, Long orderId, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("取消原因不能为空");
        }
        DistMaintenanceOrder order = requireMaintenanceOrderInStore(requireStoreId(storeUserId), orderId);
        if (!"0".equals(order.getOrderStatus()) || order.getTechnicianId() != null) {
            throw new ServiceException("技师接单后不能取消保养工单");
        }
        maintenanceOrderService.cancelFromStore(orderId, reason.trim());
    }

    /**
     * Builds a one-row work-order export after applying the same store visibility rule as detail.
     * This prevents an otherwise authenticated store user from exporting another store's order by id.
     */
    public List<StoreMaintenanceWorkOrderExportVO> listMaintenanceWorkOrderExport(Long storeUserId, Long orderId) {
        Long storeId = requireStoreId(storeUserId);
        DistMaintenanceOrder order = requireMaintenanceOrderInStore(storeId, orderId);
        DistStore store = storeService.getById(order.getStoreId() == null ? storeId : order.getStoreId());
        DistServiceTechnician technician = order.getTechnicianId() == null ? null : technicianMapper.selectById(order.getTechnicianId());
        List<DistMaintenanceOrderItem> items = maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId)
            .orderByAsc(DistMaintenanceOrderItem::getId));
        String serviceItems = items.stream()
            .map(item -> (StringUtils.hasText(item.getServiceName()) ? item.getServiceName() : "保养服务")
                + " x" + (item.getQuantity() == null ? 1 : item.getQuantity()))
            .collect(Collectors.joining("；"));
        DistUser customer = order.getUserId() == null ? null : userMapper.selectById(order.getUserId());
        String customerName = customer == null ? order.getContactName()
            : StringUtils.hasText(customer.getRealName()) ? customer.getRealName() : customer.getUsername();
        String contactPhone = StringUtils.hasText(order.getContactPhone()) ? order.getContactPhone()
            : customer == null ? null : customer.getPhone();
        return List.of(new StoreMaintenanceWorkOrderExportVO(
            order.getOrderNo(), maintenanceStatusText(order.getOrderStatus()), payStatusText(order.getPayStatus()),
            customerName, contactPhone, store == null ? null : store.getStoreName(), formatAppointmentTime(order),
            order.getFullAddress(), technician == null ? "待分配" : technician.getName(), serviceItems,
            (order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount()).toPlainString(),
            formatDateTime(order.getCreateTime()), formatDateTime(order.getFinishTime()), order.getCompletionRemark()));
    }

    private DistMaintenanceOrder requireMaintenanceOrderInStore(Long storeId, Long orderId) {
        DistMaintenanceOrder order = maintenanceOrderMapper.selectById(orderId);
        if (order == null || !ownerUserIdsAttributedToStore(storeId).contains(order.getUserId())) {
            throw new ServiceException("保养售后订单不存在或不属于当前门店");
        }
        return order;
    }

    private void assertMaintenanceOrderAssignable(DistMaintenanceOrder order) {
        if (!"0".equals(order.getOrderStatus()) || order.getTechnicianId() != null) {
            throw new ServiceException("该工单已被接单或状态已变化，不能再指派技师");
        }
    }

    private String formatAppointmentTime(DistMaintenanceOrder order) {
        String date = order.getAppointmentDate() == null ? "" : order.getAppointmentDate().toString();
        String time = order.getAppointmentTime() == null ? "" : order.getAppointmentTime();
        String value = (date + " " + time).trim();
        return StringUtils.hasText(value) ? value : null;
    }

    /**
     * BaseEntity 的创建时间使用 Date，而保养订单的完工时间使用 LocalDateTime；
     * 导出时统一转换为门店可读的分钟级时间，避免将两种持久化时间类型混用。
     */
    private String formatDateTime(Date value) {
        return value == null ? null : LocalDateTime.ofInstant(value.toInstant(), ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private String formatDateTime(LocalDateTime value) {
        return value == null ? null : value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }

    private String maintenanceStatusText(String value) {
        return switch (value == null ? "" : value) {
            case "0" -> "待接单";
            case "1" -> "待处理";
            case "2" -> "服务中";
            case "3" -> "已完成";
            case "4" -> "已取消";
            default -> value;
        };
    }

    private String payStatusText(String value) {
        return "1".equals(value) ? "已支付" : "未支付";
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
                if ("4".equals(maintenanceOrder.getOrderStatus())) {
                    result.setCancelReason(maintenanceOrder.getRemark());
                }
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
                if ("4".equals(rescueOrder.getOrderStatus())) {
                    result.setCancelReason(rescueOrder.getCancelReason());
                }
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
        ServiceTechnicianPerformanceVO performance = technicianMapper.selectLivePerformance(technicianId);
        result.setRating(performance == null ? source.getRating() : performance.getRating());
        result.setServiceCount(performance == null ? source.getServiceCount() : performance.getServiceCount());
        result.setRescueCount(performance == null ? source.getRescueCount() : performance.getRescueCount());
        result.setMaintenanceCount(performance == null ? source.getMaintenanceCount() : performance.getMaintenanceCount());
        return result;
    }

    private Set<Long> carOrderIdsInStore(Long storeId) {
        return carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>().select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId))
            .stream().map(CarOrder::getId).collect(Collectors.toSet());
    }

    /**
     * 归属表是用户与业务员关系的唯一业务事实。只按 store_id 取用户集合即可覆盖该门店内全部业务员，
     * 不需要也不能把店长本人限定为收益受益人，否则同门店业务员服务的客户订单会被错误过滤。
     */
    private Set<Long> ownerUserIdsAttributedToStore(Long storeId) {
        return ownerSalesmanAttributionMapper.selectList(new LambdaQueryWrapper<DistOwnerSalesmanAttribution>()
                .select(DistOwnerSalesmanAttribution::getOwnerUserId)
                .eq(DistOwnerSalesmanAttribution::getStoreId, storeId)
                .isNotNull(DistOwnerSalesmanAttribution::getSalesmanUserId))
            .stream()
            .map(DistOwnerSalesmanAttribution::getOwnerUserId)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());
    }

    /**
     * 保养单和救援单的门店快照在派单时写入，优先于技术人员当前归属用于订单权限判断。
     * 数据库尚未执行快照迁移时返回空集合，保持原有购车订单路径可用且不泄露历史工单。
     */
    private Set<Long> maintenanceOrderIdsInStore(Long storeId) {
        if (!hasStoreSnapshotColumn("dist_maintenance_order")) {
            return Collections.emptySet();
        }
        return maintenanceOrderMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrder>()
                .select(DistMaintenanceOrder::getId)
                .eq(DistMaintenanceOrder::getStoreId, storeId))
            .stream().map(DistMaintenanceOrder::getId).collect(Collectors.toSet());
    }

    private Set<Long> rescueOrderIdsInStore(Long storeId) {
        if (!hasStoreSnapshotColumn("dist_rescue_order")) {
            return Collections.emptySet();
        }
        return rescueOrderMapper.selectList(new LambdaQueryWrapper<DistRescueOrder>()
                .select(DistRescueOrder::getId)
                .eq(DistRescueOrder::getStoreId, storeId))
            .stream().map(DistRescueOrder::getId).collect(Collectors.toSet());
    }

    /**
     * 列表与详情必须使用相同的门店范围，避免列表可见但详情被拒绝，或直接传 ID 越权读取。
     */
    private boolean isAfterSaleCaseInStore(DistAfterSaleCase afterSaleCase, CarOrder carOrder, Long storeId) {
        if (carOrder != null && java.util.Objects.equals(carOrder.getStoreId(), storeId)) {
            return true;
        }
        if (afterSaleCase.getSourceOrderId() == null || !StringUtils.hasText(afterSaleCase.getSourceOrderType())) {
            return false;
        }
        String sourceType = afterSaleCase.getSourceOrderType().trim();
        if ("maintenance".equalsIgnoreCase(sourceType) && hasStoreSnapshotColumn("dist_maintenance_order")) {
            DistMaintenanceOrder order = maintenanceOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            return order != null && java.util.Objects.equals(order.getStoreId(), storeId);
        }
        if ("rescue".equalsIgnoreCase(sourceType) && hasStoreSnapshotColumn("dist_rescue_order")) {
            DistRescueOrder order = rescueOrderMapper.selectById(afterSaleCase.getSourceOrderId());
            return order != null && java.util.Objects.equals(order.getStoreId(), storeId);
        }
        return false;
    }

    /** 将三个独立来源压缩为同一个 SQL 分组，防止后续状态、关键词条件改变 OR 的结合关系。 */
    private void appendAfterSaleStoreScope(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DistAfterSaleCase> wrapper,
                                           Set<Long> carOrderIds, Set<Long> maintenanceOrderIds, Set<Long> rescueOrderIds) {
        boolean hasScope = false;
        if (!carOrderIds.isEmpty()) {
            wrapper.in(DistAfterSaleCase::getCarOrderId, carOrderIds);
            hasScope = true;
        }
        if (!maintenanceOrderIds.isEmpty()) {
            if (hasScope) {
                wrapper.or();
            }
            wrapper.eq(DistAfterSaleCase::getSourceOrderType, "maintenance")
                .in(DistAfterSaleCase::getSourceOrderId, maintenanceOrderIds);
            hasScope = true;
        }
        if (!rescueOrderIds.isEmpty()) {
            if (hasScope) {
                wrapper.or();
            }
            wrapper.eq(DistAfterSaleCase::getSourceOrderType, "rescue")
                .in(DistAfterSaleCase::getSourceOrderId, rescueOrderIds);
        }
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
        result.setId(source.getId()); result.setRecordType("case"); result.setCaseNo(source.getCaseNo()); result.setCaseType(source.getCaseType());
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

    /** 将保养履约单映射成订单中心共用的售后行，金额和状态仍以原订单为准。 */
    private AfterSaleCaseVO toMaintenanceAfterSaleVO(DistMaintenanceOrder source, DistUser user) {
        AfterSaleCaseVO result = new AfterSaleCaseVO();
        result.setId(source.getId());
        result.setRecordType("maintenance");
        result.setCaseNo(source.getOrderNo());
        result.setCaseType("maintenance");
        result.setSourceOrderType("maintenance");
        result.setSourceOrderId(source.getId());
        result.setUserId(source.getUserId());
        result.setTitle("保养服务");
        result.setContent(source.getFullAddress());
        result.setCaseStatus(source.getOrderStatus());
        result.setTotalAmount(source.getTotalAmount());
        result.setTechnicianId(source.getTechnicianId());
        result.setStoreId(source.getStoreId());
        result.setCreateTime(toLocalDateTime(source.getCreateTime()));
        result.setCustomerName(user == null ? source.getContactName()
            : StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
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
