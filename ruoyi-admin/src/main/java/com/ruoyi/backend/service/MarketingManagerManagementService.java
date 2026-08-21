package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistMarketingManagerApplicationLog;
import com.ruoyi.backend.entity.domain.DistStoreEmployment;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.dto.MarketingManagerApplicationQueryDTO;
import com.ruoyi.backend.entity.vo.AppManagerTeamMemberVO;
import com.ruoyi.backend.entity.vo.AppManagerTeamOrderVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.vo.MarketingManagerApplicationDetailVO;
import com.ruoyi.backend.entity.vo.MarketingManagerApplicationLogVO;
import com.ruoyi.backend.entity.vo.MarketingManagerApplicationVO;
import com.ruoyi.backend.entity.vo.MarketingManagerDetailVO;
import com.ruoyi.backend.entity.vo.MarketingManagerRosterVO;
import com.ruoyi.backend.entity.vo.MarketingManagerSummaryVO;
import com.ruoyi.backend.entity.vo.MarketingManagerTeamMemberManageVO;
import com.ruoyi.backend.entity.vo.MarketingManagerTeamOrderManageVO;
import com.ruoyi.backend.mapper.DistMarketingManagerApplicationLogMapper;
import com.ruoyi.backend.mapper.DistMarketingManagerApplicationMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/** 管理端营销主管台账、名册和受控团队信息查询。 */
@Service
@RequiredArgsConstructor
public class MarketingManagerManagementService {

    private static final Set<String> APPLICATION_STATUSES = Set.of(
        "pending_store_review", "pending_contract", "approved_pending_contract", "rejected", "effective", "not_qualified");

    private final DistMarketingManagerApplicationMapper applicationMapper;
    private final DistMarketingManagerApplicationLogMapper logMapper;
    private final DistUserRoleService distUserRoleService;
    private final StoreEmploymentService storeEmploymentService;
    private final IDistReferralRewardService referralRewardService;

    public MarketingManagerSummaryVO getSummary() {
        MarketingManagerSummaryVO summary = new MarketingManagerSummaryVO();
        // 统计栏表示当前资格事实，不能按申请历史计数，否则同一用户重复申请会重复占用实时指标。
        summary.setPendingReviewCount(countCurrentRole("pending_store_review"));
        summary.setPendingContractCount(countCurrentRole("pending_contract", "approved_pending_contract"));
        summary.setEffectiveCount(countCurrentRole("effective"));
        summary.setRejectedCount(countCurrentRole("rejected"));
        summary.setApplicationCount(applicationMapper.selectCount(new LambdaQueryWrapper<>()));
        return summary;
    }

    public IPage<MarketingManagerApplicationVO> listApplications(MarketingManagerApplicationQueryDTO query) {
        MarketingManagerApplicationQueryDTO safeQuery = query == null ? new MarketingManagerApplicationQueryDTO() : query;
        validateApplicationQuery(safeQuery);
        Page<MarketingManagerApplicationVO> page = new Page<>(
            PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 10, 100));
        IPage<MarketingManagerApplicationVO> result = applicationMapper.selectApplicationPage(page, safeQuery);
        result.getRecords().forEach(this::maskApplicationPhone);
        return result;
    }

    public MarketingManagerApplicationDetailVO getApplicationDetail(Long applicationId) {
        MarketingManagerApplicationVO application = applicationId == null ? null : applicationMapper.selectApplicationDetail(applicationId);
        if (application == null) {
            throw new ServiceException("营销主管申请记录不存在");
        }
        MarketingManagerApplicationDetailVO detail = new MarketingManagerApplicationDetailVO();
        copyApplication(application, detail);
        maskApplicationPhone(detail);
        List<MarketingManagerApplicationLogVO> logs = logMapper.selectList(
                new LambdaQueryWrapper<DistMarketingManagerApplicationLog>()
                    .eq(DistMarketingManagerApplicationLog::getApplicationId, applicationId)
                    .orderByAsc(DistMarketingManagerApplicationLog::getOccurredAt)
                    .orderByAsc(DistMarketingManagerApplicationLog::getId))
            .stream().map(this::toLogVo).toList();
        detail.setLogs(logs);
        return detail;
    }

    public IPage<MarketingManagerRosterVO> listManagers(Integer pageNum, Integer pageSize, String keyword,
                                                          Long storeId, Long companyId) {
        Page<MarketingManagerRosterVO> page = new Page<>(PageUtils.normalizePageNum(pageNum),
            PageUtils.normalizePageSize(pageSize, 10, 100));
        IPage<MarketingManagerRosterVO> result = applicationMapper.selectRosterPage(page,
            StringUtils.trimToNull(keyword), storeId, companyId);
        result.getRecords().forEach(this::maskRosterPhone);
        return result;
    }

    public MarketingManagerDetailVO getManagerDetail(Long userId) {
        MarketingManagerRosterVO roster = userId == null ? null : applicationMapper.selectRosterByUserId(userId);
        if (roster == null) {
            throw new ServiceException("营销主管不存在或任职已失效");
        }
        DistUserRole role = distUserRoleService.getById(userId);
        DistStoreEmployment employment = storeEmploymentService.getOne(new LambdaQueryWrapper<DistStoreEmployment>()
            .eq(DistStoreEmployment::getUserId, userId)
            .eq(DistStoreEmployment::getEmploymentType, "marketing_manager")
            .eq(DistStoreEmployment::getEmploymentStatus, "effective")
            .orderByDesc(DistStoreEmployment::getEffectiveAt)
            .last("LIMIT 1"), false);
        AppReferralManagerVO managerInfo = referralRewardService.getManagerInfo(userId);
        MarketingManagerDetailVO detail = new MarketingManagerDetailVO();
        copyRoster(roster, detail);
        maskRosterPhone(detail);
        detail.setQualifiedOrderCount(role == null ? null : role.getMgrOrderCount());
        detail.setTargetOrderCount(role == null ? null : role.getMgrTargetCount());
        detail.setEmploymentStatus(employment == null ? null : employment.getEmploymentStatus());
        if (managerInfo != null && managerInfo.getTeamOverview() != null) {
            detail.setMonthlyManagerBonusCents(managerInfo.getTeamOverview().getMonthlyManagerBonusCents());
            detail.setRewardEligibleCount(managerInfo.getTeamOverview().getRewardEligibleCount());
        }
        return detail;
    }

    public IPage<MarketingManagerTeamMemberManageVO> listManagerMembers(Long userId, Integer pageNum, Integer pageSize,
                                                                          String keyword, String roleType, String depthScope) {
        assertEffectiveManager(userId);
        IPage<AppManagerTeamMemberVO> page = referralRewardService.listManagerTeamMembers(userId, pageNum, pageSize,
            StringUtils.trimToNull(keyword), StringUtils.trimToNull(roleType), StringUtils.trimToNull(depthScope));
        return page.convert(this::toTeamMemberVo);
    }

    public IPage<MarketingManagerTeamOrderManageVO> listManagerOrders(Long userId, Integer pageNum, Integer pageSize) {
        assertEffectiveManager(userId);
        IPage<AppManagerTeamOrderVO> page = referralRewardService.listManagerTeamOrders(userId, pageNum, pageSize);
        return page.convert(this::toTeamOrderVo);
    }

    private void assertEffectiveManager(Long userId) {
        if (userId == null || applicationMapper.selectRosterByUserId(userId) == null) {
            throw new ServiceException("营销主管不存在或任职已失效");
        }
    }

    private long countCurrentRole(String... statuses) {
        return distUserRoleService.count(new LambdaQueryWrapper<DistUserRole>()
            .in(DistUserRole::getMgrStatus, statuses));
    }

    private void validateApplicationQuery(MarketingManagerApplicationQueryDTO query) {
        String status = StringUtils.trimToNull(query.getStatus());
        if (status != null && !APPLICATION_STATUSES.contains(status)) {
            throw new ServiceException("不支持的营销主管申请状态");
        }
        String source = StringUtils.trimToNull(query.getSourceType());
        if (source != null && !Set.of("app_submission", "legacy_initialization").contains(source)) {
            throw new ServiceException("不支持的申请记录来源");
        }
        query.setStatus(status);
        query.setSourceType(source);
        query.setKeyword(StringUtils.trimToNull(query.getKeyword()));
        query.setApproverKeyword(StringUtils.trimToNull(query.getApproverKeyword()));
    }

    private MarketingManagerApplicationLogVO toLogVo(DistMarketingManagerApplicationLog source) {
        MarketingManagerApplicationLogVO target = new MarketingManagerApplicationLogVO();
        target.setId(source.getId());
        target.setEventType(source.getEventType());
        target.setPreviousStatus(source.getPreviousStatus());
        target.setCurrentStatus(source.getCurrentStatus());
        target.setOperatorId(source.getOperatorId());
        target.setOperatorName(source.getOperatorName());
        target.setReason(source.getReason());
        target.setOccurredAt(source.getOccurredAt());
        return target;
    }

    private MarketingManagerTeamMemberManageVO toTeamMemberVo(AppManagerTeamMemberVO source) {
        MarketingManagerTeamMemberManageVO target = new MarketingManagerTeamMemberManageVO();
        target.setUserId(source.getUserId());
        target.setUsername(source.getUsername());
        target.setRoleType(source.getRoleType());
        target.setDepth(source.getDepth());
        target.setDirectBranchName(source.getDirectBranchName());
        target.setQualifiedOrderCount(source.getQualifiedOrderCount());
        target.setDirectChildCount(source.getDirectChildCount());
        target.setPeerManagerStop(source.getPeerManagerStop());
        return target;
    }

    private MarketingManagerTeamOrderManageVO toTeamOrderVo(AppManagerTeamOrderVO source) {
        MarketingManagerTeamOrderManageVO target = new MarketingManagerTeamOrderManageVO();
        target.setOrderId(source.getOrderId());
        target.setOrderNo(source.getOrderNo());
        target.setOwnerName(source.getOwnerName());
        target.setPaymentType(source.getPaymentType());
        target.setOrderStatus(source.getOrderStatus());
        target.setPurchaseStage(source.getPurchaseStage());
        target.setTotalAmountCents(source.getTotalAmountCents());
        target.setDepositAmountCents(source.getDepositAmountCents());
        target.setDepositPaidTime(source.getDepositPaidTime());
        target.setDeliveredTime(source.getDeliveredTime());
        target.setCreateTime(source.getCreateTime());
        return target;
    }

    private void copyApplication(MarketingManagerApplicationVO source, MarketingManagerApplicationVO target) {
        target.setId(source.getId());
        target.setUserId(source.getUserId());
        target.setApplicantName(source.getApplicantName());
        target.setUsername(source.getUsername());
        target.setPhone(source.getPhone());
        target.setBaseRole(source.getBaseRole());
        target.setCompanyId(source.getCompanyId());
        target.setCompanyName(source.getCompanyName());
        target.setStoreId(source.getStoreId());
        target.setStoreName(source.getStoreName());
        target.setQualifiedOrderCount(source.getQualifiedOrderCount());
        target.setTargetOrderCount(source.getTargetOrderCount());
        target.setApplicationStatus(source.getApplicationStatus());
        target.setApproverId(source.getApproverId());
        target.setApproverName(source.getApproverName());
        target.setAppliedAt(source.getAppliedAt());
        target.setReviewedAt(source.getReviewedAt());
        target.setRejectReason(source.getRejectReason());
        target.setContractRecordId(source.getContractRecordId());
        target.setContractNo(source.getContractNo());
        target.setContractStatus(source.getContractStatus());
        target.setContractSignedAt(source.getContractSignedAt());
        target.setEffectiveAt(source.getEffectiveAt());
        target.setSourceType(source.getSourceType());
    }

    private void copyRoster(MarketingManagerRosterVO source, MarketingManagerRosterVO target) {
        target.setUserId(source.getUserId());
        target.setRealName(source.getRealName());
        target.setUsername(source.getUsername());
        target.setPhone(source.getPhone());
        target.setBaseRole(source.getBaseRole());
        target.setCompanyId(source.getCompanyId());
        target.setCompanyName(source.getCompanyName());
        target.setStoreId(source.getStoreId());
        target.setStoreName(source.getStoreName());
        target.setEffectiveAt(source.getEffectiveAt());
        target.setEmploymentApprovedAt(source.getEmploymentApprovedAt());
        target.setContractRecordId(source.getContractRecordId());
        target.setContractNo(source.getContractNo());
        target.setContractStatus(source.getContractStatus());
        target.setContractSignedAt(source.getContractSignedAt());
        target.setDirectTeamCount(source.getDirectTeamCount());
        target.setTeamTotalCount(source.getTeamTotalCount());
        target.setManagerBonusTotalCents(source.getManagerBonusTotalCents());
    }

    private void maskApplicationPhone(MarketingManagerApplicationVO application) {
        application.setPhone(maskPhone(application.getPhone()));
    }

    private void maskRosterPhone(MarketingManagerRosterVO roster) {
        roster.setPhone(maskPhone(roster.getPhone()));
    }

    private String maskPhone(String phone) {
        if (StringUtils.isBlank(phone) || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
