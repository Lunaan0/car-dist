package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistRegionQualificationService;
import com.ruoyi.server.service.*;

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

/**
 * 按门店地址和区县公司控制状态计算区域晋升；12 家门店达标后不因撤店自动降级。
 */
@Service
@RequiredArgsConstructor
public class DistRegionQualificationServiceImpl
    extends ServiceImpl<DistRegionQualificationMapper, DistRegionQualification> implements IDistRegionQualificationService {

    public static final int PROVINCE_STORE_THRESHOLD = 12;
    private final IDistStoreService storeService;

    @Transactional(rollbackFor = Exception.class)
    public DistRegionQualification evaluateProvinceByStore(Long storeId) {
        DistStore source = storeService.getById(storeId);
        if (source == null || source.getProvinceAgentId() == null
            || !StringUtils.hasText(source.getProvinceName())) {
            return null;
        }
        long count = storeService.count(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getProvinceAgentId, source.getProvinceAgentId())
            .eq(DistStore::getProvinceName, source.getProvinceName())
            .eq(DistStore::getStatus, "0")
            .eq(DistStore::getContractStatus, "signed")
            .eq(DistStore::getDistrictControlStatus, "effective"));
        DistRegionQualification qualification = findProvince(
            source.getProvinceAgentId(), source.getProvinceName());
        LocalDateTime now = LocalDateTime.now();
        if (qualification == null) {
            qualification = new DistRegionQualification();
            qualification.setAgentUserId(source.getProvinceAgentId());
            qualification.setAgencyLevel("province");
            qualification.setProvinceName(source.getProvinceName());
            qualification.setThresholdStoreCount(PROVINCE_STORE_THRESHOLD);
            qualification.setQualificationStatus("tracking");
            qualification.setNoDowngrade(true);
            qualification.setCreateTime(now);
        }
        qualification.setEffectiveStoreCount((int) Math.min(Integer.MAX_VALUE, count));
        qualification.setLastEvaluatedAt(now);
        qualification.setUpdateTime(now);
        if (count >= PROVINCE_STORE_THRESHOLD
            && "tracking".equals(qualification.getQualificationStatus())) {
            qualification.setQualificationStatus("qualified");
            qualification.setFirstQualifiedAt(now);
        }
        // 已达标/已生效状态绝不因后续门店减少而回退。
        saveOrUpdate(qualification);
        return qualification;
    }

    public DistRegionQualification requireQualifiedProvince(Long agentUserId) {
        DistRegionQualification result = getOne(new LambdaQueryWrapper<DistRegionQualification>()
            .eq(DistRegionQualification::getAgentUserId, agentUserId)
            .eq(DistRegionQualification::getAgencyLevel, "province")
            .in(DistRegionQualification::getQualificationStatus, "qualified", "pending_contract", "effective")
            .orderByDesc(DistRegionQualification::getFirstQualifiedAt)
            .last("LIMIT 1"), false);
        if (result == null) {
            throw new ServiceException("省级区域授权需先达到12家区县公司确认有效的签约门店");
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void markPendingContract(Long qualificationId) {
        DistRegionQualification qualification = getById(qualificationId);
        if (qualification != null && "qualified".equals(qualification.getQualificationStatus())) {
            qualification.setQualificationStatus("pending_contract");
            qualification.setUpdateTime(LocalDateTime.now());
            updateById(qualification);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void activateByContract(DistContractSignRecord contract) {
        DistRegionQualification qualification = getById(contract.getBizId());
        if (qualification == null || !"province".equals(qualification.getAgencyLevel())) {
            throw new ServiceException("区域授权合同关联的晋升记录不存在");
        }
        qualification.setQualificationStatus("effective");
        qualification.setSourceContractRecordId(contract.getId());
        qualification.setEffectiveAt(contract.getSignedAt());
        qualification.setUpdateTime(LocalDateTime.now());
        updateById(qualification);
    }

    public boolean isEffectiveProvince(Long agentUserId, Long storeId) {
        DistStore store = storeService.getById(storeId);
        if (store == null || agentUserId == null || !StringUtils.hasText(store.getProvinceName())) {
            return false;
        }
        return count(new LambdaQueryWrapper<DistRegionQualification>()
            .eq(DistRegionQualification::getAgentUserId, agentUserId)
            .eq(DistRegionQualification::getAgencyLevel, "province")
            .eq(DistRegionQualification::getProvinceName, store.getProvinceName())
            .eq(DistRegionQualification::getQualificationStatus, "effective")) > 0;
    }

    private DistRegionQualification findProvince(Long agentUserId, String provinceName) {
        return getOne(new LambdaQueryWrapper<DistRegionQualification>()
            .eq(DistRegionQualification::getAgentUserId, agentUserId)
            .eq(DistRegionQualification::getAgencyLevel, "province")
            .eq(DistRegionQualification::getProvinceName, provinceName)
            .last("LIMIT 1"), false);
    }
}
