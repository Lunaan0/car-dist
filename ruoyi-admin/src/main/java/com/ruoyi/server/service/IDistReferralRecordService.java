package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistReferralRecord;

import com.ruoyi.server.mapper.DistReferralRecordMapper;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistReferralRecord 表的 MyBatis-Plus 服务契约。 */
public interface IDistReferralRecordService extends IService<DistReferralRecord> {
    int countMarketingManagerQualifiedOrders(Long promoterUserId);
    int countStoreQualifiedOrders(Long promoterUserId, Long storeId);
    int countValidVehicleReferrals(Long referrerId);
    long countLoanSettlementQualifiedOrders(Long referrerId, LocalDateTime windowStart, LocalDateTime windowEnd);
    long countLoanSettlementOccupiedOffsetOrders(Long referrerId, LocalDateTime windowStart, LocalDateTime windowEnd);
    int countByBusinessStage(Long referrerId, String stage);
    void applyBusinessStageFilter(LambdaQueryWrapper<DistReferralRecord> query, String stage);
    String resolveBusinessStatus(DistReferralRecord record);
}
