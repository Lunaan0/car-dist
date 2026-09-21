package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistIncomeCompatibilityDecision;

import com.ruoyi.server.mapper.DistIncomeCompatibilityDecisionMapper;

import org.springframework.dao.DuplicateKeyException;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import java.util.List;

import java.util.Map;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistIncomeCompatibilityDecision 表的 MyBatis-Plus 服务契约。 */
public interface IDistIncomeCompatibilityDecisionService extends IService<DistIncomeCompatibilityDecision> {
    String RULE_VERSION = "income_compatibility_v2";
    boolean decide(Long orderId, Long beneficiaryUserId, String candidateIncomeType, Long directPromoterUserId);
    List<Map<String, Object>> matrix();
}
