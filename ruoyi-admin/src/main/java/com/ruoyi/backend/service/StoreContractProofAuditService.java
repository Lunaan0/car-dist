package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.dto.DistStoreContractProofAuditDTO;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 门店线下签约证明审核编排。
 *
 * <p>线下证明属于门店主数据，但审核通过后的合同生效、推荐奖励和区域资格必须由既有合同领域服务统一完成。
 * 本服务只负责审核前置校验和审核留痕，避免绕开合同服务直接把门店改为已签约。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreContractProofAuditService {

    private final DistStoreMapper distStoreMapper;
    private final DistAccessScopeService distAccessScopeService;
    private final IDistContractSignRecordService contractSignRecordService;

    @Transactional(rollbackFor = Exception.class)
    public void audit(Long storeId, DistStoreContractProofAuditDTO dto, Long auditorUserId, String auditorName) {
        distAccessScopeService.assertStoreAccessible(storeId, true);
        // 审核与证明上传必须串行。行锁保证审核人看到的附件不会在业务提交中途被替换。
        DistStore store = distStoreMapper.selectByIdForUpdate(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        String currentStatus = store.getContractStatus();
        boolean legacyPendingSign = "pending_sign".equalsIgnoreCase(currentStatus)
            && StringUtils.isNotEmpty(store.getContractUrl());
        if (!"pending".equalsIgnoreCase(currentStatus) && !legacyPendingSign) {
            throw new ServiceException("当前门店不处于待审核状态，请刷新后重试");
        }
        if (StringUtils.isEmpty(store.getContractUrl())) {
            throw new ServiceException("门店未上传签约证明，无法审核");
        }
        if (!java.util.Objects.equals(store.getContractProofVersion(), dto.getProofVersion())) {
            throw new ServiceException("签约证明已更新，请刷新后重新审核");
        }

        String result = dto.getResult();
        String remark = StringUtils.trim(dto.getRemark());
        if (!"approved".equals(result) && !"rejected".equals(result)) {
            throw new ServiceException("审核结果仅支持通过或驳回");
        }
        if ("rejected".equals(result) && StringUtils.isEmpty(remark)) {
            throw new ServiceException("驳回原因不能为空");
        }
        LocalDateTime auditedAt = LocalDateTime.now();
        if ("approved".equals(result)) {
            // 合同服务会创建或复用合同记录、同步门店/荐店摘要并投递幂等签约事件。
            contractSignRecordService.approveOfflineStoreContractProof(storeId, store.getContractUrl());
        }

        // 审核通过时，合同领域服务已在同一事务中同步门店为 signed；审核驳回则由本服务把当前待审核状态
        // （pending 或历史 pending_sign）落为 rejected。两条路径分别带上预期状态，避免并发请求覆盖已发生的签约事实。
        boolean approved = "approved".equals(result);
        // 驳回只需把当前待审核状态落为 rejected；历史误进入 pending_sign 的记录也必须使用其原状态做 CAS。
        String expectedStatus = approved ? "signed" : currentStatus;
        int updated = distStoreMapper.update(null, new LambdaUpdateWrapper<DistStore>()
            .eq(DistStore::getId, storeId)
            .eq(DistStore::getContractProofVersion, dto.getProofVersion())
            .eq(DistStore::getContractStatus, expectedStatus)
            .set(!approved, DistStore::getContractStatus, "rejected")
            .set(DistStore::getContractAuditByUserId, auditorUserId)
            .set(DistStore::getContractAuditBy, auditorName)
            .set(DistStore::getContractAuditTime, auditedAt)
            .set(DistStore::getContractAuditRemark, remark)
            .set(DistStore::getUpdateBy, auditorName)
            .set(DistStore::getUpdateTime, auditedAt));
        if (updated != 1) {
            throw new ServiceException("门店审核状态已变化，请刷新后重试");
        }
    }
}
