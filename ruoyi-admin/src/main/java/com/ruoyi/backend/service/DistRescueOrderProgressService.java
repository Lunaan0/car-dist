package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.ruoyi.backend.mapper.DistRescueOrderProgressMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 救援订单进度记录服务。
 *
 * <p>当前只有一个实现且没有替代策略，直接承载通用持久化和进度查询能力，
 * 减少无扩展价值的接口与 Impl 层级。</p>
 */
@Service
public class DistRescueOrderProgressService
    extends ServiceImpl<DistRescueOrderProgressMapper, DistRescueOrderProgress> {

    /**
     * 按订单查询进度轨迹，供 App 端展示救援进展。
     */
    public List<DistRescueOrderProgress> listByOrderId(Long orderId) {
        return list(new LambdaQueryWrapper<DistRescueOrderProgress>()
            .eq(DistRescueOrderProgress::getOrderId, orderId)
            .orderByAsc(DistRescueOrderProgress::getId));
    }
}
