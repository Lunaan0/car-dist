package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.mapper.DistRescueOrderProgressMapper;
import com.ruoyi.backend.service.IDistRescueOrderProgressService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 救援订单进度记录 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
@Service
public class DistRescueOrderProgressServiceImpl extends ServiceImpl<DistRescueOrderProgressMapper, DistRescueOrderProgress> implements IDistRescueOrderProgressService {

    @Override
    public List<DistRescueOrderProgress> listByOrderId(Long orderId) {
        return list(new LambdaQueryWrapper<DistRescueOrderProgress>()
            .eq(DistRescueOrderProgress::getOrderId, orderId)
            .orderByAsc(DistRescueOrderProgress::getId));
    }
}
