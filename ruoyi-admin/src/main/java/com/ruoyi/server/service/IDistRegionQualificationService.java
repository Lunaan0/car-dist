package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistContractSignRecord;

import com.ruoyi.server.entity.domain.DistRegionQualification;

import com.ruoyi.server.entity.domain.DistStore;

import com.ruoyi.server.mapper.DistRegionQualificationMapper;

import com.ruoyi.common.exception.ServiceException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistRegionQualification 表的 MyBatis-Plus 服务契约。 */
public interface IDistRegionQualificationService extends IService<DistRegionQualification> {
    int PROVINCE_STORE_THRESHOLD = 12;
    DistRegionQualification evaluateProvinceByStore(Long storeId);
    DistRegionQualification requireQualifiedProvince(Long agentUserId);
    void markPendingContract(Long qualificationId);
    void activateByContract(DistContractSignRecord contract);
    boolean isEffectiveProvince(Long agentUserId, Long storeId);
}
