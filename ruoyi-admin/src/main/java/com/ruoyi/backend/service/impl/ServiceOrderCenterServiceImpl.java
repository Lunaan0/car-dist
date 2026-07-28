package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.dto.ServiceOrderPageDTO;
import com.ruoyi.backend.entity.vo.ServiceOrderVO;
import com.ruoyi.backend.entity.vo.ServiceOrderItemVO;
import com.ruoyi.backend.mapper.DistAccessoryOrderItemMapper;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.service.IServiceOrderCenterService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ServiceOrderCenterServiceImpl implements IServiceOrderCenterService {
    private final DistAccessoryOrderMapper accessoryOrderMapper;
    private final DistAccessoryOrderItemMapper accessoryOrderItemMapper;
    private final DistChargingOrderMapper chargingOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistRescueOrderMapper rescueOrderMapper;

    @Override
    public IPage<ServiceOrderVO> list(ServiceOrderPageDTO query) {
        query = query == null ? new ServiceOrderPageDTO() : query;
        String type = normalizeType(query.getOrderType());
        int pageNum = PageUtils.normalizePageNum(query.getPageNum());
        int pageSize = PageUtils.normalizePageSize(query.getPageSize(), 10, 100);
        Page<?> page = new Page<>(pageNum, pageSize);
        if ("accessory".equals(type)) {
            return accessoryOrderMapper.selectPage((Page<DistAccessoryOrder>) page, new LambdaQueryWrapper<DistAccessoryOrder>()
                    .like(query.getOrderNo() != null, DistAccessoryOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistAccessoryOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistAccessoryOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistAccessoryOrder::getCreateTime)).convert(this::accessoryVo);
        }
        if ("charging".equals(type)) {
            return chargingOrderMapper.selectPage((Page<DistChargingOrder>) page, new LambdaQueryWrapper<DistChargingOrder>()
                    .like(query.getOrderNo() != null, DistChargingOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistChargingOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistChargingOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistChargingOrder::getCreateTime)).convert(this::chargingVo);
        }
        if ("maintenance".equals(type)) {
            return maintenanceOrderMapper.selectPage((Page<DistMaintenanceOrder>) page, new LambdaQueryWrapper<DistMaintenanceOrder>()
                    .like(query.getOrderNo() != null, DistMaintenanceOrder::getOrderNo, query.getOrderNo())
                    .eq(query.getUserId() != null, DistMaintenanceOrder::getUserId, query.getUserId())
                    .eq(query.getOrderStatus() != null, DistMaintenanceOrder::getOrderStatus, query.getOrderStatus())
                    .orderByDesc(DistMaintenanceOrder::getCreateTime)).convert(this::maintenanceVo);
        }
        return rescueOrderMapper.selectPage((Page<DistRescueOrder>) page, new LambdaQueryWrapper<DistRescueOrder>()
                .like(query.getOrderNo() != null, DistRescueOrder::getOrderNo, query.getOrderNo())
                .eq(query.getUserId() != null, DistRescueOrder::getUserId, query.getUserId())
                .eq(query.getOrderStatus() != null, DistRescueOrder::getOrderStatus, query.getOrderStatus())
                .orderByDesc(DistRescueOrder::getCreateTime)).convert(this::rescueVo);
    }

    @Override
    public ServiceOrderVO getDetail(String orderType, Long id) {
        String type = normalizeType(orderType);
        ServiceOrderVO result;
        if ("accessory".equals(type)) {
            result = accessoryVo(accessoryOrderMapper.selectById(id));
            if (result != null) {
                result.setAccessoryItems(accessoryOrderItemMapper.selectList(new LambdaQueryWrapper<DistAccessoryOrderItem>()
                                .eq(DistAccessoryOrderItem::getOrderId, id))
                        .stream()
                        .map(this::accessoryItemVo)
                        .collect(Collectors.toList()));
            }
        }
        else if ("charging".equals(type)) result = chargingVo(chargingOrderMapper.selectById(id));
        else if ("maintenance".equals(type)) result = maintenanceVo(maintenanceOrderMapper.selectById(id));
        else result = rescueVo(rescueOrderMapper.selectById(id));
        if (result == null) throw new ServiceException("订单不存在");
        return result;
    }

    /**
     * 对后台订单中心执行统一逻辑删除。只有已完成或已取消的订单才允许删除，
     * 防止待付款、处理中或服务中的订单在运营视图中被误隐藏。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void softDelete(String orderType, Long id) {
        if (id == null) {
            throw new ServiceException("订单ID不能为空");
        }
        String type = normalizeType(orderType);
        int affectedRows;
        if ("accessory".equals(type)) {
            DistAccessoryOrder order = accessoryOrderMapper.selectById(id);
            assertDeletable(order != null && isAccessoryFinalStatus(order.getOrderStatus()));
            affectedRows = accessoryOrderMapper.deleteById(id);
        } else if ("charging".equals(type)) {
            DistChargingOrder order = chargingOrderMapper.selectById(id);
            assertDeletable(order != null && isChargingFinalStatus(order));
            affectedRows = chargingOrderMapper.deleteById(id);
        } else if ("maintenance".equals(type)) {
            DistMaintenanceOrder order = maintenanceOrderMapper.selectById(id);
            assertDeletable(order != null && isServiceFinalStatus(order.getOrderStatus()));
            affectedRows = maintenanceOrderMapper.deleteById(id);
        } else {
            DistRescueOrder order = rescueOrderMapper.selectById(id);
            assertDeletable(order != null && isServiceFinalStatus(order.getOrderStatus()));
            affectedRows = rescueOrderMapper.deleteById(id);
        }
        if (affectedRows != 1) {
            throw new ServiceException("订单不存在或已删除，请刷新后重试");
        }
    }

    private String normalizeType(String type) {
        if ("accessory".equals(type) || "charging".equals(type) || "maintenance".equals(type) || "rescue".equals(type)) return type;
        throw new ServiceException("订单类型不合法");
    }
    private void assertDeletable(boolean deletable) { if (!deletable) throw new ServiceException("仅已完成或已取消的订单可删除"); }
    private boolean isAccessoryFinalStatus(Integer status) { return status != null && (status == 2 || status == 3); }
    private boolean isChargingFinalStatus(DistChargingOrder order) { return order.getOrderStatus() == com.ruoyi.backend.enums.OrderStatus.COMPLETED || order.getOrderStatus() == com.ruoyi.backend.enums.OrderStatus.CANCELED; }
    private boolean isServiceFinalStatus(String status) { return "3".equals(status) || "4".equals(status); }
    private ServiceOrderVO accessoryVo(DistAccessoryOrder x) {
        if (x == null) return null;
        ServiceOrderVO v = base(x.getId(), "accessory", x.getOrderNo(), x.getUserId(),
                String.valueOf(x.getOrderStatus()), null, x.getTotalAmount(), x.getCreateTime());
        v.setContactName(x.getReceiverName());
        v.setContactPhone(x.getReceiverPhone());
        v.setSummary(x.getReceiverAddress());
        // Installation and delivery are order snapshots. Returning them avoids inferring historical fulfilment from current store settings.
        v.setInstallationMethod(x.getInstallationMethod());
        v.setDeliveryMethod(x.getDeliveryMethod());
        v.setCancelReason(x.getCancelReason());
        return v;
    }
    private ServiceOrderItemVO accessoryItemVo(DistAccessoryOrderItem item) {
        ServiceOrderItemVO v = new ServiceOrderItemVO();
        v.setAccessoryName(item.getAccessoryName());
        v.setAccessoryImage(item.getAccessoryImage());
        v.setCategoryName(item.getCategoryName());
        v.setPrice(item.getPrice());
        v.setQuantity(item.getQuantity());
        v.setTotalAmount(item.getTotalAmount());
        return v;
    }
    private ServiceOrderVO chargingVo(DistChargingOrder x) { if (x == null) return null; ServiceOrderVO v=base(x.getId(),"charging",x.getOrderNo(),x.getUserId(),String.valueOf(x.getOrderStatus()),String.valueOf(x.getPayStatus()),x.getTotalAmount(),x.getCreateTime());v.setSummary("站点ID: " + x.getStationId() + " / 充电桩ID: " + x.getPileId());return v; }
    private ServiceOrderVO maintenanceVo(DistMaintenanceOrder x) { if (x == null) return null; ServiceOrderVO v=base(x.getId(),"maintenance",x.getOrderNo(),x.getUserId(),x.getOrderStatus(),x.getPayStatus(),x.getTotalAmount(),x.getCreateTime());v.setContactName(x.getContactName());v.setContactPhone(x.getContactPhone());v.setSummary(x.getAppointmentDate()+" "+x.getAppointmentTime()+" / "+x.getFullAddress());return v; }
    private ServiceOrderVO rescueVo(DistRescueOrder x) { if (x == null) return null; ServiceOrderVO v=base(x.getId(),"rescue",x.getOrderNo(),x.getUserId(),x.getOrderStatus(),null,x.getTotalAmount(),x.getCreateTime());v.setContactName(x.getContactName());v.setContactPhone(x.getContactPhone());v.setSummary(x.getServiceName()+" / "+x.getFullAddress());return v; }
    private ServiceOrderVO base(Long id,String type,String no,Long userId,String status,String pay,java.math.BigDecimal amount,Date time){ServiceOrderVO v=new ServiceOrderVO();v.setId(id);v.setOrderType(type);v.setOrderNo(no);v.setUserId(userId);v.setOrderStatus(status);v.setPayStatus(pay);v.setTotalAmount(amount);v.setCreateTime(time);return v;}
}
