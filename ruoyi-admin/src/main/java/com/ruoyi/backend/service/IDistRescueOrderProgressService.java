package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 救援订单进度记录 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistRescueOrderProgressService extends IService<DistRescueOrderProgress> {

    /**
     * 按订单查询进度轨迹，供 App 端展示救援进展。
     */
    List<DistRescueOrderProgress> listByOrderId(Long orderId);
}
