package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistAgentSnapshot;
import com.ruoyi.backend.entity.domain.DistUser;

import java.util.List;

/**
 * 订单分销链路快照服务。
 *
 * <p>快照用于固定订单创建时的客户上级链路，后续组织关系调整不应反向改变既有订单的分佣归属。
 * 该服务只保存事实快照，不负责实时追溯或修正组织关系。</p>
 */
public interface IDistAgentSnapshotService extends IService<DistAgentSnapshot> {

    /**
     * 为指定订单固化客户的上级分销链路。
     *
     * @param orderId 已成功创建的订单主键
     * @param customerUserId 订单实际购车人主键
     * @param chain 从当前客户向上追溯得到的分销用户链路；允许为空，表示没有可用上级链路
     */
    void createSnapshot(Long orderId, Long customerUserId, List<DistUser> chain);
}
