package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.entity.dto.MarketingManagerStoreApplyDTO;
import com.ruoyi.server.entity.dto.MarketingManagerAdminQueryDTO;
import com.ruoyi.server.entity.vo.AppMarketingManagerApplicationVO;
import com.ruoyi.server.entity.vo.AppMarketingManagerStoreVO;
import com.ruoyi.server.entity.vo.MarketingManagerAdminVO;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractSignatureProgressStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistContractParticipantMapper;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistContractSignRecordMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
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
 * 车主或业务员营销主管晋升的门店选择、门店审核和资格生效服务。
 *
 * <p>营销主管是叠加在基础账号上的业务资格：车主始终保留 owner，业务员始终保留 salesman。
 * 门店审核仅代表甲方同意合作；申请人签署营销主管劳务合作协议后，才建立正式任职并参与管理奖。</p>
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
    private final IDistUserRoleService distUserRoleService;
    private final IDistReferralRecordService distReferralRecordService;
    private final DistCompanyMapper distCompanyMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final DistContractParticipantMapper participantMapper;
    private final DistUserMapper distUserMapper;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IDistStoreEmploymentService storeEmploymentService;
    private final StorePersonnelApplicationNotificationService personnelApplicationNotificationService;
    private final MarketingManagerApplicationAuditService marketingManagerApplicationAuditService;
    /**
     * 合同服务反向依赖本服务完成签约后的身份激活。使用 Provider 延迟取用，避免审批事务与合同编排
     * 在 Bean 创建阶段形成循环依赖，同时仍让两者运行在同一 Spring 事务中。
     */
    private final ObjectProvider<IDistContractSignRecordService> contractSignRecordServiceProvider;

    /**
     * 后台审核列表直接按主管角色状态在数据库分页，避免先分页用户再在内存过滤造成总数和页内容不一致。
     * 接口只开放现行流程的三个可审计状态；未传状态时默认展示最需要处理的待审核申请。
     */
    public IPage<MarketingManagerAdminVO> listAdminApplications(MarketingManagerAdminQueryDTO query) {
        MarketingManagerAdminQueryDTO safeQuery = query == null
            ? new MarketingManagerAdminQueryDTO() : query;
        String status = StringUtils.trimToNull(safeQuery.getStatus());
        if (status == null) status = STATUS_PENDING_REVIEW;
        if (!Set.of(STATUS_PENDING_REVIEW, STATUS_PENDING_CONTRACT, STATUS_REJECTED, STATUS_EFFECTIVE).contains(status)) {
            throw new ServiceException("不支持的营销主管申请状态");
        }
        Page<MarketingManagerAdminVO> page = new Page<>(
            PageUtils.normalizePageNum(safeQuery.getPageNum()),
            PageUtils.normalizePageSize(safeQuery.getPageSize(), 10, 100));
        IPage<MarketingManagerAdminVO> result = distUserMapper.selectMarketingManagerApplicationPage(
            page, StringUtils.trimToNull(safeQuery.getKeyword()), safeQuery.getStoreId(), status);
        result.getRecords().forEach(row -> row.setPhone(maskPhone(row.getPhone())));
        return result;
    }

    /** 系统后台审核入口，仍复用门店审核事务，确保生效条件和任职记录只有一套实现。 */
    @Transactional(rollbackFor = Exception.class)
    public void approveFromAdmin(Long operatorId, Long applicantUserId) {
        DistUser applicant = requireUser(applicantUserId);
        approve(operatorId, applicant.getStoreId(), applicant);
    }

    /** 系统后台驳回入口，审核原因会原样保存到申请记录并在 App 状态页展示。 */
    @Transactional(rollbackFor = Exception.class)
    public void rejectFromAdmin(Long operatorId, Long applicantUserId, String reason) {
        DistUser applicant = requireUser(applicantUserId);
        reject(operatorId, applicant.getStoreId(), applicant, reason);
    }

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

    /** 业务员只能看到当前所属门店；车主可以在全部可审核门店中选择。 */
    public List<AppMarketingManagerStoreVO> listSelectableStores(Long userId) {
        DistUser user = requireUser(userId);
        List<AppMarketingManagerStoreVO> stores = listSelectableStores();
        if (user.getRoleType() == DistUserRoleType.OWNER) {
            return stores;
        }
        if (user.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("只有车主或业务员账号可以申请营销主管");
        }
        return stores.stream()
            .filter(store -> Objects.equals(store.getStoreId(), user.getStoreId()))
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
        boolean effective = STATUS_EFFECTIVE.equals(status)
            && storeEmploymentService.isEffectiveManager(userId, user.getStoreId());
        return AppMarketingManagerApplicationVO.builder()
            .status(status)
            .statusText(statusText(status))
            .qualifiedOrderCount(qualifiedCount)
            .targetOrderCount(target)
            .canSelectStore(selectable)
            .canViewTeam(effective)
            .canSignContract(STATUS_PENDING_CONTRACT.equals(status))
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
        if (role != null && STATUS_PENDING_REVIEW.equals(role.getMgrStatus())) {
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
        // 旧流程可能遗留尚未发起签署的合同。重新申请前将其取消，但不触碰已签历史合同。
        cancelReplaceablePendingContract(userId);

        if (!salesmanApplicant) {
            user.setStoreId(store.getId());
            user.setCompanyId(company.getId());
            user.setIsStoreEmployee(false);
        }
        // 营销主管是叠加资格，申请状态只写入角色表。不得借用基础账号的在岗状态或启停状态，
        // 否则审批中的车主/业务员会在账号管理和在线人员列表中被错误显示为待审核、待签合同或被强制启用。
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
        LocalDateTime appliedAt = LocalDateTime.now();
        role.setMgrApplyTime(appliedAt);
        role.setMgrApprovedAt(null);
        role.setMgrApproverId(null);
        role.setMgrRejectReason(null);
        boolean roleSaved = newRole
            ? distUserRoleService.save(role)
            : distUserRoleService.updateById(role);
        if (!roleSaved) {
            throw new ServiceException("保存营销主管门店申请状态失败");
        }
        // 角色表只保留当前状态；在状态落库成功后追加一条不可复用申请记录，供后台追溯重新申请历史。
        marketingManagerApplicationAuditService.recordSubmitted(user, role);
        // 统一消息服务会延后到当前申请事务提交后发送；失败不能回滚已经提交的申请。
        personnelApplicationNotificationService.notifyPendingApplication(user, true, appliedAt);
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

        LocalDateTime approvedAt = LocalDateTime.now();
        // 审批只代表门店作为甲方确认合作。车主继续走车主入口，原生业务员继续走业务员入口；
        // 在合同签署完成前绝不能创建有效任职或开放管理奖。
        // 门店审核结果属于主管资格流程，不得覆盖申请人原有的账号启停、在岗状态和基础身份。
        // 待签合同状态由 dist_user_role.mgr_status 单独承载，避免后台“账号状态”出现 pending_contract。
        applicant.setUpdateBy("store-review:" + managerUserId);
        if (!distUserService.updateById(applicant)) {
            throw new ServiceException("通过营销主管加入申请失败");
        }
        role.setIsMarketingMgr(false);
        role.setMgrStatus(STATUS_PENDING_CONTRACT);
        role.setMgrApprovedAt(approvedAt);
        role.setMgrApproverId(managerUserId);
        role.setMgrEffectiveAt(null);
        role.setContractSigned(false);
        role.setMgrRejectReason(null);
        role.setMgrOrderCount(qualifiedCount);
        if (!distUserRoleService.updateById(role)) {
            throw new ServiceException("保存营销主管门店审核结果失败");
        }
        marketingManagerApplicationAuditService.recordReview(applicant, role, managerUserId, true, approvedAt, null);
        // 合同由审核事务创建，避免出现审核已通过但 App 没有待签合同的断裂状态。
        contractSignRecordServiceProvider.getObject().prepareMarketingManagerContract(applicant.getId());
        personnelApplicationNotificationService.notifyMarketingManagerDecision(applicant, true, null);
        return true;
    }

    /** 门店拒绝后，车主恢复车主身份；既有业务员保留原门店、账号和业务员身份。 */
    @Transactional(rollbackFor = Exception.class)
    public boolean reject(Long managerUserId, Long storeId, DistUser applicant) {
        return reject(managerUserId, storeId, applicant, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean reject(Long managerUserId, Long storeId, DistUser applicant, String reason) {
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
            .set(DistUser::getUpdateBy, "store-review-reject:" + managerUserId);
        if (applicant.getRoleType() == DistUserRoleType.OWNER) {
            reset.set(DistUser::getLevel, DistUserLevel.OWNER)
                .set(DistUser::getStoreId, null)
                .set(DistUser::getCompanyId, null)
                .set(DistUser::getIsStoreEmployee, false);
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
        role.setMgrRejectReason(StringUtils.defaultIfBlank(StringUtils.trim(reason),
            "门店未通过本次加入申请，可重新选择其他门店"));
        if (!distUserRoleService.updateById(role)) {
            throw new ServiceException("保存营销主管门店拒绝结果失败");
        }
        marketingManagerApplicationAuditService.recordReview(applicant, role, managerUserId, false,
            LocalDateTime.now(), role.getMgrRejectReason());
        personnelApplicationNotificationService.notifyMarketingManagerDecision(applicant, false, role.getMgrRejectReason());
        return true;
    }

    /** 审核通过后才能创建或读取营销主管合同；甲方确认由本次审核记录承担。 */
    public DistCompany requireApprovedForContract(DistUser user) {
        if (user == null) {
            throw new ServiceException("营销主管申请人不存在");
        }
        DistUserRole role = distUserRoleService.getById(user.getId());
        if (role == null || (!STATUS_PENDING_CONTRACT.equals(role.getMgrStatus())
            && !STATUS_EFFECTIVE.equals(role.getMgrStatus()))) {
            throw new ServiceException("请先等待门店审核通过，再签署营销主管劳务合作协议");
        }
        if (role.getMgrApprovedAt() == null || user.getCompanyId() == null || user.getStoreId() == null) {
            throw new ServiceException("门店审核信息不完整，暂不能生成营销主管劳务合作协议");
        }
        DistCompany company = requireEnabledStoreCompany(user.getCompanyId());
        if (!Objects.equals(company.getStoreId(), user.getStoreId())) {
            throw new ServiceException("营销主管合同门店与审核结果不一致");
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

    /** 合同生成时冻结当前每笔有效订单的管理奖配置，配置缺失时保留历史默认 1000 元。 */
    public long getConfiguredManagerRewardCents() {
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Long configured = config == null ? null : config.getManagerRewardCents();
        return configured != null && configured >= 0 ? configured : 100_000L;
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
        // 主管申请状态从角色表读取，不能再把 job_status 当作状态机的一部分；基础账号可能本来就是停用、
        // 在职或离职，资格失效只能回退资格与临时门店归属，不能替用户改写这些基础状态。
        boolean pendingReview = role != null && STATUS_PENDING_REVIEW.equals(role.getMgrStatus());
        boolean pendingContract = role != null && STATUS_PENDING_CONTRACT.equals(role.getMgrStatus());
        if (!pendingReview && !pendingContract) return;

        cancelPendingContractForQualificationLoss(userId);

        LambdaUpdateWrapper<DistUser> reset = new LambdaUpdateWrapper<DistUser>()
            .eq(DistUser::getId, userId)
            .set(DistUser::getUpdateBy, "manager-qualification-compensation");
        // 既有业务员无论处于审核还是待签阶段，都不得因资格失效被回退成车主。
        if (user.getRoleType() == DistUserRoleType.SALESMAN) {
            reset.set(DistUser::getLevel, DistUserLevel.SALESMAN)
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
            role.setMgrStatus("not_qualified");
            role.setMgrApprovedAt(null);
            role.setMgrApproverId(null);
            role.setMgrRejectReason("有效推荐订单不足，请重新达到晋升条件后选择门店");
            if (!distUserRoleService.updateById(role)) {
                throw new ServiceException("恢复营销主管资格状态失败");
            }
            marketingManagerApplicationAuditService.recordQualificationLost(userId, role.getMgrRejectReason());
        }
    }

    /**
     * 合同签署完成后才正式生效。这里不转换基础账号：车主仍是车主，业务员仍是业务员；
     * 主管资格和有效门店任职由合同服务在同一事务内继续落库。
     */
    public DistUser activateAfterSigning(DistContractSignRecord contract) {
        DistUser user = requireUser(contract.getUserId());
        DistCompany company = requireEnabledStoreCompany(contract.getCompanyId());
        if ((user.getRoleType() != DistUserRoleType.OWNER && user.getRoleType() != DistUserRoleType.SALESMAN)
            || !Objects.equals(user.getCompanyId(), contract.getCompanyId())
            || !Objects.equals(user.getStoreId(), company.getStoreId())) {
            throw new ServiceException("合同签署账号或门店主体与审核结果不一致");
        }
        // 合同签署只激活主管资格和门店任职关系；车主/业务员基础账号状态由原账号生命周期管理，
        // 因此这里不更新 dist_user，避免签约动作意外启用、停用或改写在岗状态。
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
        DistUserRole role = distUserRoleService.getById(applicant.getId());
        boolean pendingManagerApplication = role != null && STATUS_PENDING_REVIEW.equals(role.getMgrStatus());
        // 普通业务员入职继续使用原有 pending 在岗状态；营销主管申请则仅依据角色表状态判断。
        if (!JOB_PENDING_REVIEW.equals(applicant.getJobStatus()) && !pendingManagerApplication) {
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
        contract.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
        contract.setProviderStatus("store_application_replaced");
        contract.setUpdateBy("manager-store-application");
        if (contractMapper.updateById(contract) != 1) {
            throw new ServiceException("撤销原待签协议失败，请稍后重试");
        }
        marketingManagerApplicationAuditService.recordContractCancelled(userId, "重新选择门店，已撤销原待签协议");
        participantMapper.delete(new LambdaQueryWrapper<com.ruoyi.server.entity.domain.DistContractParticipant>()
            .eq(com.ruoyi.server.entity.domain.DistContractParticipant::getContractRecordId,
                contract.getId()));
    }

    private void cancelPendingContractForQualificationLoss(Long userId) {
        DistContractSignRecord contract = findActiveContract(userId);
        if (contract == null || contract.getContractStatus() == ContractStatus.SIGNED) {
            return;
        }
        contract.setContractStatus(ContractStatus.CANCELLED);
        contract.setSignatureProgressStatus(ContractSignatureProgressStatus.TERMINAL);
        contract.setProviderStatus("manager_qualification_lost");
        contract.setUpdateBy("manager-qualification-compensation");
        if (contractMapper.updateById(contract) != 1) {
            throw new ServiceException("撤销失效的待签门店合作协议失败");
        }
        marketingManagerApplicationAuditService.recordContractCancelled(userId, "营销主管资格失效，已撤销待签协议");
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
            && Boolean.TRUE.equals(role.getIsMarketingMgr())
            && storeEmploymentService.isEffectiveManager(user.getId(), user.getStoreId())) {
            return STATUS_EFFECTIVE;
        }
        // 已申请但后续有效推荐单回退时，不应继续暴露“重新申请”入口。
        // 已生效的业务员不受此限制（上方已优先返回 effective）。
        if (count < target) return "not_qualified";
        if (role != null && STATUS_PENDING_REVIEW.equals(role.getMgrStatus())) return STATUS_PENDING_REVIEW;
        // 审核与合同签署是两个独立门禁。待签期间不可访问团队，也不能参与主管管理奖。
        if (role != null && (STATUS_APPROVED_PENDING_CONTRACT.equals(role.getMgrStatus())
            || STATUS_PENDING_CONTRACT.equals(role.getMgrStatus()))) return STATUS_PENDING_CONTRACT;
        if (role != null && STATUS_REJECTED.equals(role.getMgrStatus())) return STATUS_REJECTED;
        return STATUS_QUALIFIED;
    }

    private String statusText(String status) {
        return switch (status) {
            case STATUS_QUALIFIED -> "已达标，请选择门店";
            case STATUS_PENDING_REVIEW -> "门店审核中";
            case STATUS_REJECTED -> "门店未通过，可重新申请";
            case STATUS_APPROVED_PENDING_CONTRACT, STATUS_PENDING_CONTRACT -> "门店审核已通过，请签署营销主管劳务合作协议";
            case STATUS_EFFECTIVE -> "营销主管已生效";
            default -> "继续完成有效推荐";
        };
    }

    private int resolveTarget(DistUserRole role) {
        if (role != null && STATUS_EFFECTIVE.equals(role.getMgrStatus())
            && role.getMgrTargetCount() != null && role.getMgrTargetCount() > 0) {
            // 已生效主管保留其生效时审计快照，避免后台规则变更追溯影响既有资格。
            return role.getMgrTargetCount();
        }
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        if (config != null && config.getManagerTargetOrderCount() != null
            && config.getManagerTargetOrderCount() > 0) {
            return config.getManagerTargetOrderCount();
        }
        return DEFAULT_TARGET;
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

    private String maskPhone(String phone) {
        if (StringUtils.isBlank(phone) || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
