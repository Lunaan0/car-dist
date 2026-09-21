package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistStoreEmploymentService;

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

/** 门店正式任职关系的统一维护入口。 */
@Service
public class DistStoreEmploymentServiceImpl extends ServiceImpl<DistStoreEmploymentMapper, DistStoreEmployment> implements IDistStoreEmploymentService {

    @Transactional(rollbackFor = Exception.class)
    public void activateManager(DistUser user, DistContractSignRecord contract) {
        if (user == null || user.getStoreId() == null) {
            throw new ServiceException("营销主管必须先绑定门店，才能签署门店合作协议");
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
        if (!save(employment)) {
            throw new ServiceException("建立营销主管门店任职关系失败");
        }
    }

    /**
     * 门店审核通过后直接建立营销主管任职，不再要求先生成合同。
     * 幂等条件使用“用户 + 门店 + 任职类型”，避免重复审核或接口重放产生多条有效任职。
     */
    @Transactional(rollbackFor = Exception.class)
    public void activateManagerFromApproval(DistUser user, Long approvedBy, LocalDateTime approvedAt) {
        if (user == null || user.getId() == null || user.getStoreId() == null) {
            throw new ServiceException("营销主管必须先绑定门店，才能建立任职关系");
        }
        DistStoreEmployment existing = getOne(new LambdaQueryWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getUserId, user.getId())
            .eq(DistStoreEmployment::getStoreId, user.getStoreId())
            .eq(DistStoreEmployment::getEmploymentType, "marketing_manager")
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .last("LIMIT 1"), false);
        if (existing != null) {
            return;
        }
        LocalDateTime effectiveAt = approvedAt == null ? LocalDateTime.now() : approvedAt;
        DistStoreEmployment employment = new DistStoreEmployment();
        employment.setUserId(user.getId());
        employment.setStoreId(user.getStoreId());
        employment.setEmploymentType("marketing_manager");
        employment.setEmploymentStatus("effective");
        employment.setEffectiveAt(effectiveAt);
        employment.setApprovedBy(approvedBy);
        employment.setApprovedAt(effectiveAt);
        employment.setVersion(0);
        employment.setCreateTime(LocalDateTime.now());
        if (!save(employment)) {
            throw new ServiceException("建立营销主管门店任职关系失败");
        }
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

    /**
     * 查询指定门店当前有效任职关系对应的员工 ID。
     *
     * <p>该查询与 {@link #isEffectiveEmployee(Long, Long)} 使用完全相同的生效时间和失效时间口径，
     * 供交付员工下拉列表复用，避免列表可选范围与确认交付时的服务端资格校验不一致。</p>
     */
    public List<Long> listEffectiveEmployeeUserIds(Long storeId) {
        if (storeId == null) {
            return Collections.emptyList();
        }
        LocalDateTime now = LocalDateTime.now();
        return list(new LambdaQueryWrapper<DistStoreEmployment>()
            .select(DistStoreEmployment::getUserId)
            .eq(DistStoreEmployment::getStoreId, storeId)
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .le(DistStoreEmployment::getEffectiveAt, now)
            .and(q -> q.isNull(DistStoreEmployment::getExpireAt)
                .or().gt(DistStoreEmployment::getExpireAt, now)))
            .stream()
            .map(DistStoreEmployment::getUserId)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
    }

    /** 批量返回当前门店所有有效营销主管，供人员列表一次性完成身份分组。 */
    public List<Long> listEffectiveManagerUserIds(Long storeId) {
        if (storeId == null) {
            return Collections.emptyList();
        }
        LocalDateTime now = LocalDateTime.now();
        return list(new LambdaQueryWrapper<DistStoreEmployment>()
            .select(DistStoreEmployment::getUserId)
            .eq(DistStoreEmployment::getStoreId, storeId)
            .eq(DistStoreEmployment::getEmploymentType, "marketing_manager")
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .le(DistStoreEmployment::getEffectiveAt, now)
            .and(q -> q.isNull(DistStoreEmployment::getExpireAt)
                .or().gt(DistStoreEmployment::getExpireAt, now)))
            .stream().map(DistStoreEmployment::getUserId).filter(java.util.Objects::nonNull)
            .distinct().toList();
    }
}
