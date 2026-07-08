package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
import com.ruoyi.backend.service.IDistAccessoryOrderService;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 订单主表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
public class DistAccessoryOrderServiceImpl extends ServiceImpl<DistAccessoryOrderMapper, DistAccessoryOrder> implements IDistAccessoryOrderService {

    private static final int STATUS_COMPLETED = 2;
    private static final int STATUS_CANCELLED = 3;

    @Override
    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, userId)
            .notIn(DistAccessoryOrder::getOrderStatus, STATUS_COMPLETED, STATUS_CANCELLED));
    }

    @Override
    public boolean isCancelledStatus(Integer status) {
        return status != null && status == STATUS_CANCELLED;
    }

    @Override
    public String resolveStatusText(Integer status) {
        if (status == null) {
            return "待处理";
        }
        if (status == 0) {
            return "待付款";
        }
        if (status == 1) {
            return "处理中";
        }
        if (status == STATUS_COMPLETED) {
            return "已完成";
        }
        if (status == STATUS_CANCELLED) {
            return "已取消";
        }
        return "处理中";
    }
}
