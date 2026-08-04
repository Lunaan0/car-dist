package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistStoreEmployment;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistStoreEmploymentMapper;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** 营销主管劳务合同与门店正式员工关系的唯一同步入口。 */
@Service
public class StoreEmploymentService extends ServiceImpl<DistStoreEmploymentMapper, DistStoreEmployment> {

    @Transactional(rollbackFor = Exception.class)
    public void activateManager(DistUser user, DistContractSignRecord contract) {
        if (user == null || user.getStoreId() == null) {
            throw new ServiceException("营销主管必须先绑定门店，才能签署门店劳务合同");
        }
        DistStoreEmployment existing = getOne(new LambdaQueryWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getSourceContractRecordId, contract.getId())
            .last("LIMIT 1"), false);
        if (existing != null) {
            return;
        }
        DistStoreEmployment employment = new DistStoreEmployment();
        employment.setUserId(user.getId());
        employment.setStoreId(user.getStoreId());
        employment.setEmploymentType("marketing_manager");
        employment.setEmploymentStatus("effective");
        employment.setSourceContractRecordId(contract.getId());
        employment.setContractNo(contract.getContractNo());
        employment.setEffectiveAt(contract.getSignedAt());
        employment.setApprovedAt(contract.getSignedAt());
        employment.setVersion(0);
        employment.setCreateTime(LocalDateTime.now());
        save(employment);
    }

    public boolean isEffectiveManager(Long userId, Long storeId) {
        if (userId == null || storeId == null) {
            return false;
        }
        return count(new LambdaQueryWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getUserId, userId)
            .eq(DistStoreEmployment::getStoreId, storeId)
            .eq(DistStoreEmployment::getEmploymentType, "marketing_manager")
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .le(DistStoreEmployment::getEffectiveAt, LocalDateTime.now())
            .and(q -> q.isNull(DistStoreEmployment::getExpireAt)
                .or().gt(DistStoreEmployment::getExpireAt, LocalDateTime.now()))) > 0;
    }

    /** 所有正式任职类型共用的交付资格校验，营销主管只是其中一种。 */
    public boolean isEffectiveEmployee(Long userId, Long storeId) {
        if (userId == null || storeId == null) {
            return false;
        }
        return count(new LambdaQueryWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getUserId, userId)
            .eq(DistStoreEmployment::getStoreId, storeId)
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .le(DistStoreEmployment::getEffectiveAt, LocalDateTime.now())
            .and(q -> q.isNull(DistStoreEmployment::getExpireAt)
                .or().gt(DistStoreEmployment::getExpireAt, LocalDateTime.now()))) > 0;
    }
}
