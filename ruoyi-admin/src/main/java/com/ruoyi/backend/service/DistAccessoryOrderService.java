package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.ruoyi.backend.enums.AccessoryOrderStatus;
import com.ruoyi.backend.mapper.DistAccessoryOrderMapper;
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
public class DistAccessoryOrderService extends ServiceImpl<DistAccessoryOrderMapper, DistAccessoryOrder> {

    public long countPendingByUserId(Long userId) {
        return count(new LambdaQueryWrapper<DistAccessoryOrder>()
            .eq(DistAccessoryOrder::getUserId, userId)
            .notIn(DistAccessoryOrder::getOrderStatus,
                AccessoryOrderStatus.COMPLETED.getCode(), AccessoryOrderStatus.CANCELED.getCode()));
    }

    public boolean isCancelledStatus(Integer status) {
        return AccessoryOrderStatus.CANCELED.getCode().equals(status);
    }

    public String resolveStatusText(Integer status) {
        AccessoryOrderStatus resolved = AccessoryOrderStatus.fromCode(status);
        return resolved == null ? "处理中" : resolved.getMessage();
    }
}
