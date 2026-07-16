package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistServiceTechnician;

import java.util.List;

/** 两类服务订单共用的候选、派单和技师确认规则。 */
public interface ServiceTechnicianDispatchService {
    List<DistServiceTechnician> listCandidates(String orderType);
    void assign(String orderType, Long orderId, Long technicianId);
    void accept(Long userId, String orderType, Long orderId);
}
