package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.dto.MarketingManagerStoreApplyDTO;
import com.ruoyi.backend.entity.vo.AppMarketingManagerApplicationVO;
import com.ruoyi.backend.entity.vo.AppMarketingManagerStoreVO;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.ContractType;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistContractParticipantMapper;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 车主或业务员营销主管晋升的门店选择、门店审核和账号转换服务。
 *
 * <p>车主申请阶段保留 owner 角色，审核通过后转为 salesman；既有业务员只能申请当前所属门店，
 * 审核期间保留原有组织归属。两类申请在合同完成后才建立正式营销主管任职。</p>
 */
@Service
@RequiredArgsConstructor
public class MarketingManagerOnboardingService {

    public static final String STATUS_QUALIFIED = "qualified";
    public static final String STATUS_PENDING_REVIEW = "pending_store_review";
    public static final String STATUS_REJECTED = "rejected";
    public static final String STATUS_APPROVED_PENDING_CONTRACT = "approved_pending_contract";
    public static final String STATUS_PENDING_CONTRACT = "pending_contract";
    public static final String STATUS_EFFECTIVE = "effective";
    public static final String JOB_PENDING_REVIEW = "pending";
    public static final String JOB_PENDING_CONTRACT = "pending_contract";
    public static final String JOB_ACTIVE = "active";
    private static final int DEFAULT_TARGET = 3;

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final DistUserRoleService distUserRoleService;
    private final DistReferralRecordService distReferralRecordService;
    private final DistCompanyMapper distCompanyMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final DistContractParticipantMapper participantMapper;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    /** 只展示已启用、已关联真实门店且已有可审核店长账号的门店分公司。 */
    public List<AppMarketingManagerStoreVO> listSelectableStores() {
        List<DistCompany> companies = distCompanyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "store")
            .eq(DistCompany::getStatus, "0")
            .isNotNull(DistCompany::getStoreId)
            .orderByAsc(DistCompany::getCompanyName));
        if (companies == null || companies.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> storeIds = companies.stream().map(DistCompany::getStoreId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        List<DistStore> storeRecords = distStoreService.listByIds(storeIds);
        if (storeRecords == null) storeRecords = Collections.emptyList();
        Map<Long, DistStore> stores = storeRecords.stream()
            .filter(store -> "0".equals(store.getStatus()) && store.getUserId() != null)
            .collect(Collectors.toMap(DistStore::getId, Function.identity(), (left, right) -> left));
        Set<Long> managerIds = stores.values().stream().map(DistStore::getUserId)
            .filter(Objects::nonNull).collect(Collectors.toSet());
        List<DistUser> managerRecords = managerIds.isEmpty()
            ? Collections.emptyList() : distUserService.listByIds(managerIds);
        if (managerRecords == null) managerRecords = Collections.emptyList();
        Set<Long> availableManagerIds = managerRecords.stream()
                .filter(manager -> manager.getRoleType() == DistUserRoleType.STORE
                    && !Boolean.TRUE.equals(manager.getStatus()))
                .map(DistUser::getId).collect(Collectors.toSet());

        return companies.stream().filter(company -> {
                DistStore store = stores.get(company.getStoreId());
                return store != null && availableManagerIds.contains(store.getUserId());
            })
            .map(company -> toStoreVo(company, stores.get(company.getStoreId())))
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppMarketingManagerApplicationVO getApplication(Long userId) {
        DistUser user = requireUser(userId);
        DistUserRole role = distUserRoleService.getById(userId);
        int qualifiedCount = distReferralRecordService.countMarketingManagerQualifiedOrders(userId);
        int target = resolveTarget(role);
        if (qualifiedCount < target) {
            rollbackForQualificationLoss(userId);
            user = requireUser(userId);
            role = distUserRoleService.getById(userId);
        }
        DistContractSignRecord contract = findActiveContract(userId);
        DistCompany company = user.getCompanyId() == null ? null : distCompanyMapper.selectById(user.getCompanyId());
        DistStore store = user.getStoreId() == null ? null : distStoreService.getById(user.getStoreId());

        String status = resolveApplicationStatus(user, role, contract, qualifiedCount, target);
        boolean selectable = STATUS_QUALIFIED.equals(status) || STATUS_REJECTED.equals(status);
        boolean signable = (STATUS_APPROVED_PENDING_CONTRACT.equals(status)
            || STATUS_PENDING_CONTRACT.equals(status)) && qualifiedCount >= target;
        return AppMarketingManagerApplicationVO.builder()
            .status(status)
            .statusText(statusText(status))
            .qualifiedOrderCount(qualifiedCount)
            .targetOrderCount(target)
            .canSelectStore(selectable)
            .canSignContract(signable)
            .companyId(company == null ? null : company.getId())
            .companyName(company == null ? null : company.getCompanyName())
            .storeId(store == null ? null : store.getId())
            .storeName(store == null ? null : store.getStoreName())
            .storeLocation(store == null ? null : store.getLocation())
            .rejectReason(role == null ? null : role.getMgrRejectReason())
            .contractRecordId(contract == null ? null : contract.getId())
            .contractStatus(contract == null || contract.getContractStatus() == null
                ? null : contract.getContractStatus().getCode())
            .contractTitle(contract == null ? null : contract.getContractTitle())
            .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppMarketingManagerApplicationVO submitApplication(Long userId,
                                                               MarketingManagerStoreApplyDTO dto) {
        DistUser user = requireUser(userId);
        boolean salesmanApplicant = user.getRoleType() == DistUserRoleType.SALESMAN;
        if (user.getRoleType() != DistUserRoleType.OWNER && !salesmanApplicant) {
            throw new ServiceException("只有车主或业务员账号可以提交营销主管门店申请");
        }
        DistUserRole role = distUserRoleService.getById(userId);
        int qualifiedCount = distReferralRecordService.countMarketingManagerQualifiedOrders(userId);
        int target = resolveTarget(role);
        if (qualifiedCount < target) {
            throw new ServiceException("完成" + target + "张有效购车推荐订单后才能选择门店");
        }
        if (JOB_PENDING_REVIEW.equals(user.getJobStatus())) {
            throw new ServiceException("门店正在审核当前申请，请勿重复提交");
        }
        if (role != null && STATUS_EFFECTIVE.equals(role.getMgrStatus())) {
            throw new ServiceException("营销主管已正式生效，无需重复申请");
        }

        DistCompany company = requireSelectableCompany(dto.getCompanyId());
        DistStore store = requireReviewableStore(company.getStoreId());
        if (salesmanApplicant && !Objects.equals(user.getStoreId(), store.getId())) {
            throw new ServiceException("业务员只能申请当前所属门店的营销主管职位");
        }
        cancelReplaceablePendingContract(userId);

        if (!salesmanApplicant) {
            String password = dto.getPassword() == null ? "" : dto.getPassword().trim();
            if (password.length() < 6 || password.length() > 20) {
                throw new ServiceException("业务员端登录密码长度必须在6到20位之间");
            }
            user.setStoreId(store.getId());
            user.setCompanyId(company.getId());
            user.setPassword(SecurityUtils.encryptPassword(password));
            user.setIsStoreEmployee(false);
            user.setOwnerWechatEnabled(false);
        }
        user.setJobStatus(JOB_PENDING_REVIEW);
        user.setStatus(false);
        user.setUpdateBy("manager-store-application");
        if (!distUserService.updateById(user)) {
            throw new ServiceException("提交门店加入申请失败");
        }

        boolean newRole = role == null;
        if (newRole) {
            role = new DistUserRole();
            role.setUserId(userId);
        }
        role.setMgrOrderCount(qualifiedCount);
        role.setMgrTargetCount(target);
        role.setMgrStatus(STATUS_PENDING_REVIEW);
        role.setMgrApplyTime(LocalDateTime.now());
        role.setMgrApprovedAt(null);
        role.setMgrApproverId(null);
        role.setMgrRejectReason(null);
        boolean roleSaved = newRole
            ? distUserRoleService.save(role)
            : distUserRoleService.updateById(role);
        if (!roleSaved) {
            throw new ServiceException("保存营销主管门店申请状态失败");
        }
        return getApplication(userId);
    }

    /** 门店端审核。返回 true 表示营销主管晋升申请；false 表示普通业务员注册申请。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean approve(Long managerUserId, Long storeId, DistUser applicant) {
        assertPendingApplicant(storeId, applicant);
        if (!isManagerPromotionApplicant(applicant)) {
            applicant.setJobStatus(JOB_ACTIVE);
            applicant.setIsStoreEmployee(true);
            applicant.setStatus(false);
            if (!distUserService.updateById(applicant)) {
                throw new ServiceException("同意业务员加入失败");
            }
            return false;
        }

        DistUserRole role = requirePendingManagerRole(applicant.getId());
        int qualifiedCount = distReferralRecordService.countMarketingManagerQualifiedOrders(applicant.getId());
        int target = resolveTarget(role);
        if (qualifiedCount < target) {
            throw new ServiceException("该申请人的营销主管推荐资格已失效，暂不能通过");
        }
        DistCompany company = requireSelectableCompany(applicant.getCompanyId());
        if (!Objects.equals(company.getStoreId(), storeId)) {
            throw new ServiceException("申请选择的分公司主体与当前门店不一致");
        }

        applicant.setRoleType(DistUserRoleType.SALESMAN);
        applicant.setLevel(DistUserLevel.SALESMAN);
        applicant.setOwnerWechatEnabled(true);
        applicant.setJobStatus(JOB_PENDING_CONTRACT);
        applicant.setIsStoreEmployee(false);
        applicant.setStatus(false);
        applicant.setUpdateBy("store-review:" + managerUserId);
        if (!distUserService.updateById(applicant)) {
            throw new ServiceException("通过营销主管加入申请失败");
        }
        role.setMgrStatus(STATUS_APPROVED_PENDING_CONTRACT);
        role.setMgrApprovedAt(LocalDateTime.now());
        role.setMgrApproverId(managerUserId);
        role.setMgrRejectReason(null);
        role.setMgrOrderCount(qualifiedCount);
        if (!distUserRoleService.updateById(role)) {
            throw new ServiceException("保存营销主管门店审核结果失败");
        }
        return true;
    }

    /** 门店拒绝后，车主恢复车主身份；既有业务员保留原门店、账号和业务员身份。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean reject(Long managerUserId, Long storeId, DistUser applicant) {
        assertPendingApplicant(storeId, applicant);
        if (!isManagerPromotionApplicant(applicant)) {
            applicant.setJobStatus(STATUS_REJECTED);
            applicant.setIsStoreEmployee(false);
            applicant.setStatus(true);
            if (!distUserService.updateById(applicant)) {
                throw new ServiceException("拒绝业务员申请失败");
            }
            return false;
        }

        DistUserRole role = requirePendingManagerRole(applicant.getId());
        LambdaUpdateWrapper<DistUser> reset = new LambdaUpdateWrapper<DistUser>()
            .eq(DistUser::getId, applicant.getId())
            .set(DistUser::getJobStatus, null)
            .set(DistUser::getStatus, false)
            .set(DistUser::getUpdateBy, "store-review-reject:" + managerUserId);
        if (applicant.getRoleType() == DistUserRoleType.OWNER) {
            reset.set(DistUser::getLevel, DistUserLevel.OWNER)
                .set(DistUser::getStoreId, null)
                .set(DistUser::getCompanyId, null)
                .set(DistUser::getIsStoreEmployee, false)
                .set(DistUser::getOwnerWechatEnabled, false);
        } else {
            reset.set(DistUser::getLevel, DistUserLevel.SALESMAN)
                .set(DistUser::getIsStoreEmployee, true);
        }
        if (!distUserService.update(reset)) {
            throw new ServiceException("拒绝营销主管加入申请失败");
        }
        role.setMgrStatus(STATUS_REJECTED);
        role.setMgrApproverId(managerUserId);
        role.setMgrApprovedAt(null);
        role.setMgrRejectReason("门店未通过本次加入申请，可重新选择其他门店");
        if (!distUserRoleService.updateById(role)) {
            throw new ServiceException("保存营销主管门店拒绝结果失败");
        }
        return true;
    }

    /** 合同生成前必须已经过所选门店审核。 */
    public DistCompany requireApprovedForContract(DistUser user) {
        if (user == null || user.getRoleType() != DistUserRoleType.SALESMAN
            || !Boolean.TRUE.equals(user.getOwnerWechatEnabled())
            || !JOB_PENDING_CONTRACT.equals(user.getJobStatus())) {
            throw new ServiceException("请先选择门店并等待门店审核通过，再签署门店合作协议");
        }
        DistUserRole role = distUserRoleService.getById(user.getId());
        if (role == null || (!STATUS_APPROVED_PENDING_CONTRACT.equals(role.getMgrStatus())
            && !STATUS_PENDING_CONTRACT.equals(role.getMgrStatus()))) {
            throw new ServiceException("门店审核状态不正确，请刷新后重试");
        }
        DistCompany company = requireEnabledStoreCompany(user.getCompanyId());
        if (!Objects.equals(company.getStoreId(), user.getStoreId())) {
            throw new ServiceException("所选门店分公司与账号归属不一致");
        }
        return company;
    }

    public void markContractPending(Long userId) {
        DistUserRole role = distUserRoleService.getById(userId);
        if (role == null || STATUS_EFFECTIVE.equals(role.getMgrStatus())) {
            return;
        }
        role.setMgrStatus(STATUS_PENDING_CONTRACT);
        if (!distUserRoleService.updateById(role)) {
            throw new ServiceException("更新门店合作协议签署状态失败");
        }
    }

    /**
     * 审核或待签期间推荐资格失效时，将同一账号完整退回车主状态，避免页面长期卡在审核/待签。
     * 已正式生效的营销主管不在这里自动降级，后续如需解除任职应走独立的人事流程。
     */
    @Transactional(rollbackFor = Exception.class)
    public void rollbackForQualificationLoss(Long userId) {
        if (userId == null) return;
        DistUser user = distUserService.getById(userId);
        DistUserRole role = distUserRoleService.getById(userId);
        if (user == null || (role != null && STATUS_EFFECTIVE.equals(role.getMgrStatus()))) {
            return;
        }
        boolean pendingReview = JOB_PENDING_REVIEW.equals(user.getJobStatus())
            && (user.getRoleType() == DistUserRoleType.OWNER || user.getRoleType() == DistUserRoleType.SALESMAN);
        boolean pendingContract = user.getRoleType() == DistUserRoleType.SALESMAN
            && Boolean.TRUE.equals(user.getOwnerWechatEnabled())
            && JOB_PENDING_CONTRACT.equals(user.getJobStatus());
        if (!pendingReview && !pendingContract) return;

        cancelPendingContractForQualificationLoss(userId);

        LambdaUpdateWrapper<DistUser> reset = new LambdaUpdateWrapper<DistUser>()
            .eq(DistUser::getId, userId)
            .set(DistUser::getJobStatus, null)
            .set(DistUser::getStatus, false)
            .set(DistUser::getUpdateBy, "manager-qualification-compensation");
        // 申请审核前仍为 salesman 的用户是既有业务员，不得因资格失效被回退成车主。
        if (user.getRoleType() == DistUserRoleType.SALESMAN && pendingReview) {
            reset.set(DistUser::getLevel, DistUserLevel.SALESMAN)
                .set(DistUser::getJobStatus, JOB_ACTIVE)
                .set(DistUser::getIsStoreEmployee, true);
        } else {
            reset.set(DistUser::getRoleType, DistUserRoleType.OWNER)
                .set(DistUser::getLevel, DistUserLevel.OWNER)
                .set(DistUser::getStoreId, null)
                .set(DistUser::getCompanyId, null)
                .set(DistUser::getIsStoreEmployee, false)
                .set(DistUser::getOwnerWechatEnabled, false);
        }
        if (!distUserService.update(reset)) {
            throw new ServiceException("营销主管资格失效后的账号状态恢复失败");
        }
        if (role != null) {
            role.setIsMarketingMgr(false);
            role.setContractSigned(false);
            role.setMgrStatus("not_started");
            role.setMgrApprovedAt(null);
            role.setMgrApproverId(null);
            role.setMgrRejectReason("有效推荐订单不足，请重新达到晋升条件后选择门店");
            if (!distUserRoleService.updateById(role)) {
                throw new ServiceException("恢复营销主管资格状态失败");
            }
        }
    }

    /** 合同签署完成后才放行业务员密码登录和门店员工权限。 */
    public DistUser activateAfterSigning(DistContractSignRecord contract) {
        DistUser user = requireUser(contract.getUserId());
        DistCompany company = requireEnabledStoreCompany(contract.getCompanyId());
        if (user.getRoleType() != DistUserRoleType.SALESMAN
            || !Boolean.TRUE.equals(user.getOwnerWechatEnabled())
            || !Objects.equals(user.getCompanyId(), contract.getCompanyId())
            || !Objects.equals(user.getStoreId(), company.getStoreId())) {
            throw new ServiceException("合同签署账号或门店主体与审核结果不一致");
        }
        user.setJobStatus(JOB_ACTIVE);
        user.setIsStoreEmployee(true);
        user.setStatus(false);
        user.setUpdateBy("manager-contract:" + contract.getId());
        if (!distUserService.updateById(user)) {
            throw new ServiceException("开通业务员账号失败");
        }
        return user;
    }

    public boolean isManagerPromotionApplicant(DistUser user) {
        if (user == null) return false;
        if (user.getRoleType() == DistUserRoleType.OWNER) return true;
        if (user.getRoleType() != DistUserRoleType.SALESMAN) return false;
        // 既有业务员没有车主标记。以已冻结的主管申请状态区分晋升申请与普通业务员入职，
        // 避免为了识别流程而篡改其车主身份字段。
        DistUserRole role = distUserRoleService.getById(user.getId());
        return role != null && STATUS_PENDING_REVIEW.equals(role.getMgrStatus());
    }

    private void assertPendingApplicant(Long storeId, DistUser applicant) {
        if (applicant == null || !Objects.equals(storeId, applicant.getStoreId())) {
            throw new ServiceException("待确认业务员不存在或不属于当前门店");
        }
        if (!JOB_PENDING_REVIEW.equals(applicant.getJobStatus())) {
            throw new ServiceException("该业务员不处于待确认状态");
        }
        boolean supportedRole = applicant.getRoleType() == DistUserRoleType.SALESMAN
            || applicant.getRoleType() == DistUserRoleType.OWNER;
        if (!supportedRole) {
            throw new ServiceException("待确认业务员身份不正确");
        }
    }

    private DistUserRole requirePendingManagerRole(Long userId) {
        DistUserRole role = distUserRoleService.getById(userId);
        if (role == null || !STATUS_PENDING_REVIEW.equals(role.getMgrStatus())) {
            throw new ServiceException("营销主管门店申请状态不存在或已变化");
        }
        return role;
    }

    private DistCompany requireSelectableCompany(Long companyId) {
        DistCompany company = requireEnabledStoreCompany(companyId);
        requireReviewableStore(company.getStoreId());
        return company;
    }

    /** 审核通过后合同主体只需仍为启用门店公司，不再依赖店长账号持续在线。 */
    private DistCompany requireEnabledStoreCompany(Long companyId) {
        DistCompany company = companyId == null ? null : distCompanyMapper.selectById(companyId);
        if (company == null || !"store".equals(company.getCompanyType())
            || !"0".equals(company.getStatus()) || company.getStoreId() == null) {
            throw new ServiceException("所选门店分公司不存在、未关联门店或已停用");
        }
        DistStore store = distStoreService.getById(company.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所选门店不存在或已停用");
        }
        return company;
    }

    private DistStore requireReviewableStore(Long storeId) {
        DistStore store = storeId == null ? null : distStoreService.getById(storeId);
        if (store == null || !"0".equals(store.getStatus()) || store.getUserId() == null) {
            throw new ServiceException("所选门店未启用或尚未配置审核账号");
        }
        DistUser manager = distUserService.getById(store.getUserId());
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(manager.getStatus())) {
            throw new ServiceException("所选门店暂无可用审核账号");
        }
        return store;
    }

    private void cancelReplaceablePendingContract(Long userId) {
        DistContractSignRecord contract = findActiveContract(userId);
        if (contract == null) return;
        if (contract.getContractStatus() == ContractStatus.SIGNED) {
            throw new ServiceException("门店合作协议已签署，不能重新选择门店");
        }
        if (StringUtils.isNotBlank(contract.getProviderFlowId())) {
            throw new ServiceException("电子签流程已发起，不能重新选择门店");
        }
        contract.setContractStatus(ContractStatus.CANCELLED);
        contract.setProviderStatus("store_application_replaced");
        contract.setUpdateBy("manager-store-application");
        if (contractMapper.updateById(contract) != 1) {
            throw new ServiceException("撤销原待签协议失败，请稍后重试");
        }
        participantMapper.delete(new LambdaQueryWrapper<com.ruoyi.backend.entity.domain.DistContractParticipant>()
            .eq(com.ruoyi.backend.entity.domain.DistContractParticipant::getContractRecordId,
                contract.getId()));
    }

    private void cancelPendingContractForQualificationLoss(Long userId) {
        DistContractSignRecord contract = findActiveContract(userId);
        if (contract == null || contract.getContractStatus() == ContractStatus.SIGNED) {
            return;
        }
        contract.setContractStatus(ContractStatus.CANCELLED);
        contract.setProviderStatus("manager_qualification_lost");
        contract.setUpdateBy("manager-qualification-compensation");
        if (contractMapper.updateById(contract) != 1) {
            throw new ServiceException("撤销失效的待签门店合作协议失败");
        }
    }

    private DistContractSignRecord findActiveContract(Long userId) {
        return contractMapper.selectOne(new LambdaQueryWrapper<DistContractSignRecord>()
            .eq(DistContractSignRecord::getContractType, ContractType.MARKETING_MANAGER)
            .eq(DistContractSignRecord::getBizId, userId)
            .ne(DistContractSignRecord::getContractStatus, ContractStatus.CANCELLED)
            .orderByDesc(DistContractSignRecord::getId)
            .last("LIMIT 1"));
    }

    private String resolveApplicationStatus(DistUser user, DistUserRole role,
                                            DistContractSignRecord contract,
                                            int count, int target) {
        if (role != null && STATUS_EFFECTIVE.equals(role.getMgrStatus())
            && Boolean.TRUE.equals(role.getContractSigned())) return STATUS_EFFECTIVE;
        // 已申请但后续有效推荐单回退时，不应继续暴露“重新申请”入口。
        // 已生效的业务员不受此限制（上方已优先返回 effective）。
        if (count < target) return "not_qualified";
        if (JOB_PENDING_REVIEW.equals(user.getJobStatus())) return STATUS_PENDING_REVIEW;
        if (JOB_PENDING_CONTRACT.equals(user.getJobStatus())) {
            return contract == null ? STATUS_APPROVED_PENDING_CONTRACT : STATUS_PENDING_CONTRACT;
        }
        if (role != null && STATUS_REJECTED.equals(role.getMgrStatus())) return STATUS_REJECTED;
        return STATUS_QUALIFIED;
    }

    private String statusText(String status) {
        return switch (status) {
            case STATUS_QUALIFIED -> "已达标，请选择门店";
            case STATUS_PENDING_REVIEW -> "门店审核中";
            case STATUS_REJECTED -> "门店未通过，可重新申请";
            case STATUS_APPROVED_PENDING_CONTRACT -> "审核通过，待签门店合作协议";
            case STATUS_PENDING_CONTRACT -> "门店合作协议待签署";
            case STATUS_EFFECTIVE -> "已签约，业务员账号已开通";
            default -> "继续完成有效推荐";
        };
    }

    private int resolveTarget(DistUserRole role) {
        if (role != null && role.getMgrTargetCount() != null && role.getMgrTargetCount() > 0) {
            // 申请写入角色表的目标值是资格快照。后续调整后台规则不能让已进入选店、审核或签约流程的
            // 申请人突然改变门槛，否则其合同和审核记录将无法按申请当时的业务口径审计。
            return role.getMgrTargetCount();
        }
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Integer configuredTarget = config == null ? null : config.getManagerTargetOrderCount();
        // 新申请尚无角色快照，必须读取当前生效配置；配置缺失或异常时才回退到历史三单默认值。
        return configuredTarget != null && configuredTarget > 0 ? configuredTarget : DEFAULT_TARGET;
    }

    private DistUser requireUser(Long userId) {
        DistUser user = userId == null ? null : distUserService.getById(userId);
        if (user == null) throw new ServiceException("App用户不存在");
        return user;
    }

    private AppMarketingManagerStoreVO toStoreVo(DistCompany company, DistStore store) {
        String province = StringUtils.defaultIfBlank(store.getProvinceName(), company.getProvinceName());
        String city = StringUtils.defaultIfBlank(store.getCityName(), company.getCityName());
        String district = StringUtils.defaultIfBlank(store.getDistrictName(), company.getDistrictName());
        return AppMarketingManagerStoreVO.builder()
            .companyId(company.getId()).companyName(company.getCompanyName())
            .storeId(store.getId()).storeName(store.getStoreName()).location(store.getLocation())
            .provinceName(province).cityName(city).districtName(district).build();
    }
}
