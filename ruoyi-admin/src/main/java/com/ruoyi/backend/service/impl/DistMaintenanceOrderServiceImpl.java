package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.service.IDistMaintenanceOrderService;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 上门维保预约订单 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
public class DistMaintenanceOrderServiceImpl extends ServiceImpl<DistMaintenanceOrderMapper, DistMaintenanceOrder> implements IDistMaintenanceOrderService {

    private static final String STATUS_COMPLETED = "3";
    private static final String STATUS_CANCELLED = "4";

    @Override
    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistMaintenanceOrder>()
            .eq(DistMaintenanceOrder::getUserId, userId)
            .notIn(DistMaintenanceOrder::getOrderStatus, STATUS_COMPLETED, STATUS_CANCELLED));
    }

    @Override
    public boolean isCancelledStatus(String status) {
        return STATUS_CANCELLED.equals(status);
    }

    @Override
    public String resolveStatusText(String status) {
        if ("0".equals(status)) {
            return "待接单";
        }
        if ("1".equals(status)) {
            return "服务中";
        }
        if ("2".equals(status)) {
            return "待确认";
        }
        if (STATUS_COMPLETED.equals(status)) {
            return "已完成";
        }
        if (STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "处理中";
    }
}
