package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistChargingOrderSnapshot;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 充电订单实时快照表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface IDistChargingOrderSnapshotService extends IService<DistChargingOrderSnapshot> {

    /**
     * 写入充电设备上报的订单快照。
     *
     * <p>该方法供设备协议适配器或平台回调调用，不向 App 客户端暴露写入接口。
     * 只有与充电中订单和对应充电桩匹配的快照才会被接受。</p>
     *
     * @param snapshot 设备上报的实时或终态快照
     */
    void recordDeviceSnapshot(DistChargingOrderSnapshot snapshot);
}
