package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistContractSignRecord;

import com.ruoyi.server.entity.domain.DistStoreEmployment;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.mapper.DistStoreEmploymentMapper;

import com.ruoyi.common.exception.ServiceException;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import java.util.Collections;

import java.util.List;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistStoreEmployment 表的 MyBatis-Plus 服务契约。 */
public interface IDistStoreEmploymentService extends IService<DistStoreEmployment> {
    void activateManager(DistUser user, DistContractSignRecord contract);
    void activateManagerFromApproval(DistUser user, Long approvedBy, LocalDateTime approvedAt);
    boolean isEffectiveManager(Long userId, Long storeId);
    boolean isEffectiveEmployee(Long userId, Long storeId);
    List<Long> listEffectiveEmployeeUserIds(Long storeId);
    List<Long> listEffectiveManagerUserIds(Long storeId);
}
