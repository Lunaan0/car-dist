package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.DistAfterSaleCase;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.StoreServiceOrderQueryDTO;
import com.ruoyi.backend.entity.vo.AfterSaleCaseVO;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAfterSaleCaseMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 门店订单中心跨业务查询服务。
 *
 * <p>购车和配件订单由 {@link SalesmanOrderService} 复用既有门店查询实现。本服务仅承接售后、上门和救援：
 * 售后工单通过关联购车订单的门店归属隔离；上门和救援订单没有门店快照，只能展示已指派给本门店技师的订单，
 * 从而避免未指派订单或其他门店技师订单被越权读取。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreOrderCenterService {

    private final DistAfterSaleCaseMapper afterSaleCaseMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistServiceTechnicianMapper technicianMapper;
    private final DistOrderMapper carOrderMapper;
    private final DistUserMapper userMapper;
    private final IDistStoreService storeService;

    public IPage<AfterSaleCaseVO> listAfterSaleCases(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        Long storeId = requireStoreId(storeUserId);
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> carOrderIds = carOrderIdsInStore(storeId);
        if (carOrderIds.isEmpty()) {
            return emptyPage(query);
        }
        Page<DistAfterSaleCase> page = afterSaleCaseMapper.selectPage(page(query), new LambdaQueryWrapper<DistAfterSaleCase>()
            .in(DistAfterSaleCase::getCarOrderId, carOrderIds)
            .eq(StringUtils.hasText(query.getOrderStatus()), DistAfterSaleCase::getCaseStatus, query.getOrderStatus().trim())
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistAfterSaleCase::getCaseNo, query.getKeyword().trim())
                .or().like(DistAfterSaleCase::getTitle, query.getKeyword().trim()))
            .orderByDesc(DistAfterSaleCase::getUpdateTime));
        Map<Long, DistUser> users = userMap(page.getRecords().stream().map(DistAfterSaleCase::getUserId).collect(Collectors.toSet()));
        return page.convert(item -> toAfterSaleCaseVO(item, users.get(item.getUserId())));
    }

    public IPage<ServiceOrderVO> listMaintenanceOrders(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> technicianIds = technicianIdsInStore(requireStoreId(storeUserId));
        if (technicianIds.isEmpty()) {
            return emptyPage(query);
        }
        return maintenanceOrderMapper.selectPage(page(query), new LambdaQueryWrapper<DistMaintenanceOrder>()
            .in(DistMaintenanceOrder::getTechnicianId, technicianIds)
            .eq(StringUtils.hasText(query.getOrderStatus()), DistMaintenanceOrder::getOrderStatus, query.getOrderStatus().trim())
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistMaintenanceOrder::getOrderNo, query.getKeyword().trim())
                .or().like(DistMaintenanceOrder::getContactName, query.getKeyword().trim())
                .or().like(DistMaintenanceOrder::getContactPhone, query.getKeyword().trim()))
            .orderByDesc(DistMaintenanceOrder::getCreateTime)).convert(this::toMaintenanceVO);
    }

    public IPage<ServiceOrderVO> listRescueOrders(Long storeUserId, StoreServiceOrderQueryDTO queryDTO) {
        StoreServiceOrderQueryDTO query = normalize(queryDTO);
        Set<Long> technicianIds = technicianIdsInStore(requireStoreId(storeUserId));
        if (technicianIds.isEmpty()) {
            return emptyPage(query);
        }
        return rescueOrderMapper.selectPage(page(query), new LambdaQueryWrapper<DistRescueOrder>()
            .in(DistRescueOrder::getTechnicianId, technicianIds)
            .eq(StringUtils.hasText(query.getOrderStatus()), DistRescueOrder::getOrderStatus, query.getOrderStatus().trim())
            .and(StringUtils.hasText(query.getKeyword()), wrapper -> wrapper
                .like(DistRescueOrder::getOrderNo, query.getKeyword().trim())
                .or().like(DistRescueOrder::getContactName, query.getKeyword().trim())
                .or().like(DistRescueOrder::getContactPhone, query.getKeyword().trim())
                .or().like(DistRescueOrder::getServiceName, query.getKeyword().trim()))
            .orderByDesc(DistRescueOrder::getCreateTime)).convert(this::toRescueVO);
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

    private Set<Long> carOrderIdsInStore(Long storeId) {
        return carOrderMapper.selectList(new LambdaQueryWrapper<CarOrder>().select(CarOrder::getId)
                .eq(CarOrder::getStoreId, storeId))
            .stream().map(CarOrder::getId).collect(Collectors.toSet());
    }

    private Set<Long> technicianIdsInStore(Long storeId) {
        Set<Long> userIds = userMapper.selectList(new LambdaQueryWrapper<DistUser>().select(DistUser::getId)
                .eq(DistUser::getStoreId, storeId)
                .eq(DistUser::getStatus, false))
            .stream().map(DistUser::getId).collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Collections.emptySet();
        }
        return technicianMapper.selectList(new LambdaQueryWrapper<DistServiceTechnician>().select(DistServiceTechnician::getId)
                .in(DistServiceTechnician::getUserId, userIds))
            .stream().map(DistServiceTechnician::getId).collect(Collectors.toSet());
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

    private ServiceOrderVO toMaintenanceVO(DistMaintenanceOrder source) {
        return serviceOrder(source.getId(), "maintenance", source.getOrderNo(), source.getUserId(), source.getOrderStatus(),
            source.getPayStatus(), source.getTotalAmount(), source.getCreateTime(), source.getContactName(), source.getContactPhone(),
            source.getAppointmentDate() + " " + source.getAppointmentTime() + " / " + source.getFullAddress());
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
