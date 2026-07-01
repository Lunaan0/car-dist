package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistAgentSnapshot;
import com.ruoyi.backend.entity.domain.DistUser;

import java.util.List;

public interface IDistAgentSnapshotService extends IService<DistAgentSnapshot> {

    void createSnapshot(Long orderId, Long customerUserId, List<DistUser> chain);
}