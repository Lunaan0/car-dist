package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistMarketingManagerApplication;
import com.ruoyi.backend.entity.domain.DistMarketingManagerApplicationLog;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistMarketingManagerApplicationLogMapper;
import com.ruoyi.backend.mapper.DistMarketingManagerApplicationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.system.service.ISysUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销主管申请历史的唯一写入入口。
 *
 * <p>该服务不参与资格判断，只把已经成功写入角色表、合同表的业务事实追加到申请台账和审计日志，
 * 因此不会形成第二套营销主管状态机。</p>
 */
@Service
@RequiredArgsConstructor
public class MarketingManagerApplicationAuditService {

    private final DistMarketingManagerApplicationMapper applicationMapper;
    private final DistMarketingManagerApplicationLogMapper logMapper;
    private final DistCompanyMapper companyMapper;
    private final IDistStoreService distStoreService;
    private final ISysUserService sysUserService;

    public void recordSubmitted(DistUser user, DistUserRole role) {
        if (user == null || user.getId() == null || role == null) {
            throw new ServiceException("营销主管申请审计缺少用户或资格信息");
        }
        DistCompany company = user.getCompanyId() == null ? null : companyMapper.selectById(user.getCompanyId());
        DistStore store = user.getStoreId() == null ? null : distStoreService.getById(user.getStoreId());
        DistMarketingManagerApplication application = new DistMarketingManagerApplication();
        application.setUserId(user.getId());
        application.setApplicantName(user.getRealName());
        application.setUsername(user.getUsername());
        application.setPhone(user.getPhone());
        application.setBaseRole(user.getRoleType() == null ? null : user.getRoleType().getCode());
        application.setCompanyId(user.getCompanyId());
        application.setCompanyName(company == null ? null : company.getCompanyName());
        application.setStoreId(user.getStoreId());
        application.setStoreName(store == null ? null : store.getStoreName());
        application.setQualifiedOrderCount(role.getMgrOrderCount());
        application.setTargetOrderCount(role.getMgrTargetCount());
        application.setApplicationStatus("pending_store_review");
        application.setAppliedAt(role.getMgrApplyTime() == null ? LocalDateTime.now() : role.getMgrApplyTime());
        application.setSourceType("app_submission");
        if (applicationMapper.insert(application) != 1) {
            throw new ServiceException("保存营销主管申请历史失败");
        }
        append(application.getId(), "submitted", null, "pending_store_review", null, null,
            "申请人提交营销主管门店申请", application.getAppliedAt());
    }

    public void recordReview(DistUser user, DistUserRole role, Long operatorId,
                             boolean approved, LocalDateTime reviewedAt, String reason) {
        DistMarketingManagerApplication application = requireLatest(user == null ? null : user.getId(),
            List.of("pending_store_review"));
        String status = approved ? "pending_contract" : "rejected";
        String operatorName = resolveOperatorName(operatorId);
        application.setApplicationStatus(status);
        application.setApproverId(operatorId);
        application.setApproverName(operatorName);
        application.setReviewedAt(reviewedAt == null ? LocalDateTime.now() : reviewedAt);
        application.setRejectReason(approved ? null : reason);
        if (role != null) {
            application.setQualifiedOrderCount(role.getMgrOrderCount());
            application.setTargetOrderCount(role.getMgrTargetCount());
        }
        update(application);
        append(application.getId(), approved ? "approved" : "rejected", "pending_store_review", status,
            operatorId, operatorName, approved ? "门店审核通过，等待签署营销主管劳务合作协议" : reason,
            application.getReviewedAt());
    }

    public void recordContractCreated(DistContractSignRecord contract) {
        if (contract == null || contract.getUserId() == null) return;
        DistMarketingManagerApplication application = requireLatest(contract.getUserId(),
            List.of("pending_contract", "approved_pending_contract"));
        application.setContractRecordId(contract.getId());
        application.setContractNo(contract.getContractNo());
        application.setContractStatus(contract.getContractStatus() == null ? null : contract.getContractStatus().getCode());
        update(application);
        appendOnce(application.getId(), "contract_created", "pending_contract", "pending_contract", null, null,
            "已创建营销主管劳务合作协议", LocalDateTime.now());
    }

    public void recordContractSigned(DistContractSignRecord contract) {
        if (contract == null || contract.getUserId() == null) return;
        DistMarketingManagerApplication application = requireLatest(contract.getUserId(),
            List.of("pending_contract", "approved_pending_contract", "effective"));
        LocalDateTime signedAt = contract.getSignedAt() == null ? LocalDateTime.now() : contract.getSignedAt();
        application.setApplicationStatus("effective");
        application.setContractRecordId(contract.getId());
        application.setContractNo(contract.getContractNo());
        application.setContractStatus("signed");
        application.setContractSignedAt(signedAt);
        application.setEffectiveAt(signedAt);
        update(application);
        appendOnce(application.getId(), "contract_signed", "pending_contract", "effective", null, null,
            "营销主管劳务合作协议已签署，门店任职已生效", signedAt);
    }

    public void recordQualificationLost(Long userId, String reason) {
        DistMarketingManagerApplication application = findLatest(userId,
            List.of("pending_store_review", "pending_contract"));
        if (application == null) return;
        String previous = application.getApplicationStatus();
        application.setApplicationStatus("not_qualified");
        update(application);
        appendOnce(application.getId(), "qualification_lost", previous, "not_qualified", null, null,
            reason, LocalDateTime.now());
    }

    public void recordContractCancelled(Long userId, String reason) {
        DistMarketingManagerApplication application = findLatest(userId,
            List.of("pending_contract", "approved_pending_contract"));
        if (application == null) return;
        application.setContractStatus("cancelled");
        update(application);
        appendOnce(application.getId(), "contract_cancelled", "pending_contract", "pending_contract", null, null,
            reason, LocalDateTime.now());
    }

    private DistMarketingManagerApplication requireLatest(Long userId, List<String> statuses) {
        DistMarketingManagerApplication application = findLatest(userId, statuses);
        if (application == null) {
            throw new ServiceException("营销主管申请审计记录不存在或状态已变化");
        }
        return application;
    }

    private DistMarketingManagerApplication findLatest(Long userId, List<String> statuses) {
        if (userId == null) return null;
        return applicationMapper.selectOne(new LambdaQueryWrapper<DistMarketingManagerApplication>()
            .eq(DistMarketingManagerApplication::getUserId, userId)
            .in(statuses != null && !statuses.isEmpty(), DistMarketingManagerApplication::getApplicationStatus, statuses)
            .orderByDesc(DistMarketingManagerApplication::getAppliedAt)
            .orderByDesc(DistMarketingManagerApplication::getId)
            .last("LIMIT 1"));
    }

    private void update(DistMarketingManagerApplication application) {
        if (applicationMapper.updateById(application) != 1) {
            throw new ServiceException("更新营销主管申请审计状态失败");
        }
    }

    private void appendOnce(Long applicationId, String eventType, String previousStatus, String currentStatus,
                            Long operatorId, String operatorName, String reason, LocalDateTime occurredAt) {
        long exists = logMapper.selectCount(new LambdaQueryWrapper<DistMarketingManagerApplicationLog>()
            .eq(DistMarketingManagerApplicationLog::getApplicationId, applicationId)
            .eq(DistMarketingManagerApplicationLog::getEventType, eventType));
        if (exists == 0) {
            append(applicationId, eventType, previousStatus, currentStatus, operatorId, operatorName, reason, occurredAt);
        }
    }

    private void append(Long applicationId, String eventType, String previousStatus, String currentStatus,
                        Long operatorId, String operatorName, String reason, LocalDateTime occurredAt) {
        DistMarketingManagerApplicationLog log = new DistMarketingManagerApplicationLog();
        log.setApplicationId(applicationId);
        log.setEventType(eventType);
        log.setPreviousStatus(previousStatus);
        log.setCurrentStatus(currentStatus);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setReason(reason);
        log.setOccurredAt(occurredAt == null ? LocalDateTime.now() : occurredAt);
        if (logMapper.insert(log) != 1) {
            throw new ServiceException("保存营销主管申请审计事件失败");
        }
    }

    private String resolveOperatorName(Long operatorId) {
        if (operatorId == null) return null;
        SysUser user = sysUserService.selectUserById(operatorId);
        return user == null ? null : user.getNickName();
    }
}
