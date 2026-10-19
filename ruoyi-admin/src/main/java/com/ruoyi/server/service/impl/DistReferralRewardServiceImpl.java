package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.impl.DistLoanReferralBenefitServiceImpl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistReferralReward;
import com.ruoyi.server.entity.domain.DistReferralTeamTree;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.domain.DistLoanReferralBenefit;
import com.ruoyi.server.entity.domain.DistIncomeAllocation;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistFinanceSettlement;
import com.ruoyi.server.entity.vo.AppReferralIncomeVO;
import com.ruoyi.server.entity.vo.AppReferralManagerVO;
import com.ruoyi.server.entity.vo.AppManagerTeamOrderVO;
import com.ruoyi.server.entity.vo.AppManagerTeamMemberVO;
import com.ruoyi.server.entity.vo.AppMarketingManagerApplicationVO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistReferralRewardMapper;
import com.ruoyi.server.mapper.DistReferralTeamTreeMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistIncomeAllocationMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistFinanceSettlementMapper;
import com.ruoyi.server.service.IDeliveryRuleConfigService;
import com.ruoyi.server.service.IDistReferralIncomeDetailService;
import com.ruoyi.server.service.IDistReferralRecordService;
import com.ruoyi.server.service.IDistReferralRewardService;
import com.ruoyi.server.service.IDistUserRoleService;
import com.ruoyi.server.service.IDistUserService;
import com.ruoyi.server.service.DistributorEligibilityService;
import com.ruoyi.server.service.IDistLoanReferralBenefitService;
import com.ruoyi.server.service.OwnerReferralV2RuleService;
import com.ruoyi.server.service.OwnerReferralProgramService;
import com.ruoyi.server.service.ReferralIncomeProjectionService;
import com.ruoyi.server.service.MarketingManagerOnboardingService;
import com.ruoyi.server.service.MarketingManagerTeamRuleService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

@Service
@RequiredArgsConstructor
public class DistReferralRewardServiceImpl extends ServiceImpl<DistReferralRewardMapper, DistReferralReward> implements IDistReferralRewardService {

    private static final long DEFAULT_ORDER_PAY_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_SUPPLEMENT_CENTS = 300_000L;
    private static final long DEFAULT_STORE_REFERRAL_BONUS_CENTS = 1_000_000L;
    private static final int DEFAULT_MILESTONE_TARGET = 10;
    private static final int DEFAULT_ORDER_PAY_DELAY_HRS = 24;
    private static final int DEFAULT_DELIVERY_DELAY_DAYS = 3;
    private static final String REFERRAL_TYPE_CAR = "car";
    private static final String REFERRAL_TYPE_STORE = "store";
    private static final String STATUS_CANCELLED = "cancelled";
    private static final String REFERRAL_STAGE_PENDING = "pending";
    private static final String REFERRAL_STAGE_COMPLETED = "completed";
    private static final int DEFAULT_REFERRAL_PAGE_SIZE = 20;
    private static final int MAX_REFERRAL_PAGE_SIZE = 100;

    private static final long DEFAULT_MANAGER_BONUS_CENTS = 100_000L;
    private static final int DEFAULT_MANAGER_TARGET_COUNT = 3;
    private static final String MANAGER_BONUS_TYPE = "manager_bonus";
    private static final String MANAGER_STATUS_EFFECTIVE = "effective";
    private static final String INCOME_STATUS_AVAILABLE = "available";
    private static final String INCOME_STATUS_SETTLED = "settled";

    private final IDistUserService distUserService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistReferralIncomeDetailService distReferralIncomeDetailService;
    private final DistReferralTeamTreeMapper distReferralTeamTreeMapper;
    private final DistOrderMapper distOrderMapper;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final DistributorEligibilityService distributorEligibilityService;
    private final IDistLoanReferralBenefitService loanReferralBenefitService;
    private final ReferralIncomeProjectionService referralIncomeProjectionService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final MarketingManagerTeamRuleService marketingManagerTeamRuleService;
    @Autowired
    private OwnerReferralProgramService ownerReferralProgramService;
    @Autowired
    private DistIncomeAllocationMapper incomeAllocationMapper;
    @Autowired
    private DistFinanceLedgerMapper financeLedgerMapper;
    @Autowired
    private DistFinanceSettlementMapper financeSettlementMapper;

    /**
     * 组装车主推荐收益页，只聚合身份、收益和奖励规则；推荐记录由独立分页接口提供。
     */
    @Override
    public AppReferralIncomeVO getIncomeInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }

        // 收益页只返回汇总事实，不再内嵌固定 20 条记录，避免聚合接口和台账分页互相耦合。
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward reward = getById(distUserId);
        DistLoanReferralBenefitServiceImpl.BenefitOverview benefitOverview =
            loanReferralBenefitService.getBenefitOverview(distUserId);
        ReferralIncomeProjectionService.Projection incomeProjection =
            referralIncomeProjectionService.calculate(distUserId);
        DistributorEligibilityService.PromotionEligibility promotionEligibility =
            distributorEligibilityService.getPromotionEligibility(user);
        boolean canPromote = promotionEligibility.canPromote();

        RewardRule rule = RewardRule.from(reward, deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule());
        AppReferralIncomeVO result = AppReferralIncomeVO.builder()
            .canPromote(canPromote)
            .promotionActivationState(promotionEligibility.activationState())
            .qualificationOrderId(promotionEligibility.qualificationOrderId())
            .rewardMode(benefitOverview.nextRewardMode())
            .loanBenefitStatus(buildLoanBenefitStatus(benefitOverview))
            .profileCard(buildProfileCard(user, userRole, canPromote))
            .referralRecordCount(countReferralRecords(distUserId))
            .promotionProgress(buildPromotionProgress(distUserId, userRole, rule, benefitOverview))
            .totalIncomeCents(incomeProjection.totalIncomeCents())
            .milestoneProgress(buildMilestoneProgress(distUserId, reward, rule, userRole, benefitOverview,
                countValidVehicleReferrals(distUserId)))
            .carRewardRule(buildCarRewardRule(rule))
            .storeRewardRule(buildStoreRewardRule(distUserId, reward, rule))
            .build();
        // 兼容历史单元测试手工构造服务时未提供 V3 依赖；Spring 正式运行一定会注入该服务。
        if (ownerReferralProgramService != null) {
            ownerReferralProgramService.enrichIncome(distUserId, result);
        }
        return result;
    }

    /**
     * “我的”首页与收益详情共用同一贷款结清额度口径，避免首页仍把已用于月供抵扣的推荐订单计入 10 台进度。
     * 非车主V2账户返回 null，由首页继续沿用原推荐数量展示。
     */
    @Override
    public IDistReferralRewardService.LoanSettlementMilestoneProgress getLoanSettlementMilestoneProgress(Long distUserId) {
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        if (userRole == null || !OwnerReferralV2RuleService.RULE_VERSION.equals(userRole.getReferralRuleVersion())) {
            return null;
        }
        DistLoanReferralBenefitServiceImpl.BenefitOverview overview =
            loanReferralBenefitService.getBenefitOverview(distUserId);
        return new IDistReferralRewardService.LoanSettlementMilestoneProgress(
            overview.validMilestoneCount(), overview.occupiedMonthlyOffsetCount());
    }

    /**
     * 推荐台账必须先按当前用户、阶段和关键词过滤，再执行数据库分页。
     */
    @Override
    public IPage<AppReferralIncomeVO.ReferralRecordVO> listReferralRecords(Long distUserId,
                                                                           Integer pageNum,
                                                                           Integer pageSize,
                                                                           String stage,
                                                                           String keyword) {
        int normalizedPageNum = PageUtils.normalizePageNum(pageNum);
        int normalizedPageSize = PageUtils.normalizePageSize(pageSize,
            DEFAULT_REFERRAL_PAGE_SIZE, MAX_REFERRAL_PAGE_SIZE);
        String normalizedStage = isNotBlank(stage) ? stage.trim().toLowerCase() : "";
        validateReferralStage(normalizedStage);

        LambdaQueryWrapper<DistReferralRecord> query = new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId);
        distReferralRecordService.applyBusinessStageFilter(query, normalizedStage);
        if (isNotBlank(keyword)) {
            String normalizedKeyword = keyword.trim();
            query.and(wrapper -> wrapper
                .like(DistReferralRecord::getRefereeName, normalizedKeyword)
                .or().like(DistReferralRecord::getCarModelName, normalizedKeyword)
                .or().like(DistReferralRecord::getStoreName, normalizedKeyword)
                .or().like(DistReferralRecord::getOrderNo, normalizedKeyword));
        }
        query.orderByDesc(DistReferralRecord::getId);

        IPage<DistReferralRecord> recordPage = distReferralRecordService.page(
            new Page<>(normalizedPageNum, normalizedPageSize), query);
        DistReferralReward reward = getById(distUserId);
        RewardRule rule = RewardRule.from(reward, deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule());
        return recordPage.convert(record -> buildReferralRecord(record, rule));
    }

    /**
     * 组装经理晋升页，核心信息来自团队结构、当前达标进度和本月经理奖励收入。
     */
    @Override
    public AppReferralManagerVO getManagerInfo(Long distUserId) {
        DistUser currentUser = distUserService.getById(distUserId);
        if (currentUser == null) {
            return null;
        }
        assertMarketingManagerApplicantRole(currentUser);

        DistUserRole currentRole = distUserRoleService.getById(distUserId);
        DistReferralReward reward = getById(distUserId);
        TeamContext teamContext = buildTeamContext(distUserId);

        // 经理页的达标、签约和生效状态分散在角色记录里，这里先统一折算成页面所需布尔量。
        long managerBonusCents = valueOrDefault(reward != null ? reward.getManagerBonusCents() : null, DEFAULT_MANAGER_BONUS_CENTS);
        // 页面每次打开都按真实订单重算，避免历史事件漏消费时角色表缓存长期停留在 0 单。
        int mgrOrderCount = distReferralRecordService.countMarketingManagerQualifiedOrders(distUserId);
        int mgrTargetCount = currentRole != null
            && marketingManagerTeamRuleService.isEffectiveManager(currentUser, currentRole)
            && currentRole.getMgrTargetCount() != null
            ? currentRole.getMgrTargetCount() : configuredManagerTarget();
        currentRole = syncManagerQualificationCache(distUserId, currentRole, mgrOrderCount, mgrTargetCount);
        boolean contractSigned = currentRole != null && Boolean.TRUE.equals(currentRole.getContractSigned());
        String mgrStatus = currentRole != null && isNotBlank(currentRole.getMgrStatus()) ? currentRole.getMgrStatus() : "not_qualified";
        boolean effective = marketingManagerTeamRuleService.isEffectiveManager(currentUser, currentRole);
        MonthlyManagerBonusContext monthlyBonusContext = buildMonthlyManagerBonusContext(distUserId, teamContext);
        if (!effective && mgrOrderCount < mgrTargetCount) {
            // 页面查询也执行资格失效补偿，覆盖退款事件尚未消费或历史状态不完整的情况。
            marketingManagerOnboardingService.rollbackForQualificationLoss(distUserId);
            currentUser = distUserService.getById(distUserId);
            currentRole = distUserRoleService.getById(distUserId);
            contractSigned = currentRole != null && Boolean.TRUE.equals(currentRole.getContractSigned());
            mgrStatus = currentRole != null && isNotBlank(currentRole.getMgrStatus())
                ? currentRole.getMgrStatus() : "not_qualified";
            effective = marketingManagerTeamRuleService.isEffectiveManager(currentUser, currentRole);
        }
        boolean effectiveEmployment = effective;
        AppMarketingManagerApplicationVO storeApplication =
            marketingManagerOnboardingService.getApplication(distUserId);
        boolean storeApproved = storeApplication != null
            && (MarketingManagerOnboardingService.STATUS_PENDING_CONTRACT.equals(storeApplication.getStatus())
                || MarketingManagerOnboardingService.STATUS_EFFECTIVE.equals(storeApplication.getStatus()));
        AppReferralManagerVO.PromotionProgressVO promotionProgress = buildPromotionProgress(
            mgrOrderCount, mgrTargetCount, storeApproved, effectiveEmployment);

        return AppReferralManagerVO.builder()
            .managerCard(buildManagerCard(currentRole, mgrStatus, mgrOrderCount, mgrTargetCount, contractSigned, managerBonusCents, effectiveEmployment))
            .teamOverview(buildTeamOverview(distUserId, reward, monthlyBonusContext.totalCents, teamContext))
            .teamMemberList(buildTeamMemberList(teamContext, monthlyBonusContext.branchCents))
            .promotionProgress(promotionProgress)
            .primaryAction(buildPrimaryAction(promotionProgress, storeApplication))
            .storeApplication(storeApplication)
            .build();
    }

    @Override
    public IPage<AppManagerTeamOrderVO> listManagerTeamOrders(Long distUserId,
                                                              Integer pageNum,
                                                              Integer pageSize) {
        DistUser currentUser = distUserService.getById(distUserId);
        DistUserRole currentRole = distUserRoleService.getById(distUserId);
        if (!marketingManagerTeamRuleService.isEffectiveManager(currentUser, currentRole)) {
            throw new ServiceException("仅已通过门店审核且任职有效的营销主管可查看团队订单");
        }

        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, DEFAULT_REFERRAL_PAGE_SIZE, MAX_REFERRAL_PAGE_SIZE);
        TeamContext teamContext = buildTeamContext(distUserId);
        if (teamContext.userMap.isEmpty()) {
            return new Page<>(current, size);
        }

        List<Long> teamUserIds = new ArrayList<>(teamContext.userMap.keySet());
        IPage<CarOrder> orderPage = distOrderMapper.selectPage(new Page<>(current, size),
            new LambdaQueryWrapper<CarOrder>()
                .eq(CarOrder::getOrderType, "new_car")
                .and(query -> query.in(CarOrder::getCustomerUserId, teamUserIds)
                    .or().in(CarOrder::getUserId, teamUserIds))
                .orderByDesc(CarOrder::getId));
        return orderPage.convert(order -> buildManagerTeamOrder(order, teamContext.userMap));
    }

    @Override
    public IPage<AppManagerTeamMemberVO> listManagerTeamMembers(Long distUserId,
                                                                Integer pageNum,
                                                                Integer pageSize,
                                                                String keyword,
                                                                String roleType,
                                                                String depthScope) {
        DistUser currentUser = distUserService.getById(distUserId);
        DistUserRole currentRole = distUserRoleService.getById(distUserId);
        if (!marketingManagerTeamRuleService.isEffectiveManager(currentUser, currentRole)) {
            throw new ServiceException("仅已通过门店审核且任职有效的营销主管可查看团队成员");
        }
        String normalizedRole = roleType == null ? "" : roleType.trim().toLowerCase();
        if (!normalizedRole.isEmpty() && !"owner".equals(normalizedRole) && !"salesman".equals(normalizedRole)) {
            throw new ServiceException("角色筛选值不正确");
        }
        String normalizedDepth = depthScope == null ? "" : depthScope.trim().toLowerCase();
        if (!normalizedDepth.isEmpty() && !List.of("all", "direct", "second", "deep").contains(normalizedDepth)) {
            throw new ServiceException("层级筛选值不正确");
        }

        int current = PageUtils.normalizePageNum(pageNum);
        int size = PageUtils.normalizePageSize(pageSize, DEFAULT_REFERRAL_PAGE_SIZE, MAX_REFERRAL_PAGE_SIZE);
        TeamContext context = buildTeamContext(distUserId);
        List<ManagedMemberNode> managedMembers = collectManagedMembers(distUserId, context);
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase();
        List<ManagedMemberNode> filtered = managedMembers.stream()
            .filter(node -> normalizedRole.isEmpty()
                || normalizedRole.equals(node.user.getRoleType().getCode()))
            .filter(node -> matchesDepth(node.depth, normalizedDepth))
            .filter(node -> normalizedKeyword.isEmpty()
                || defaultDisplay(node.user.getUsername()).toLowerCase().contains(normalizedKeyword))
            .sorted(Comparator.comparingInt((ManagedMemberNode node) -> node.depth)
                .thenComparing(node -> node.directBranchUserId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(node -> node.user.getId(), Comparator.nullsLast(Long::compareTo)))
            .toList();

        long from = Math.min((long) (current - 1) * size, filtered.size());
        long to = Math.min(from + size, filtered.size());
        List<AppManagerTeamMemberVO> records = filtered.subList((int) from, (int) to).stream()
            .map(node -> AppManagerTeamMemberVO.builder()
                .userId(node.user.getId())
                .username(defaultDisplay(node.user.getUsername()))
                .avatar(node.user.getAvatar())
                .roleType(node.user.getRoleType().getCode())
                .depth(node.depth)
                .directBranchUserId(node.directBranchUserId)
                .directBranchName(defaultDisplay(context.userMap.get(node.directBranchUserId).getUsername()))
                .qualifiedOrderCount(distReferralRecordService.countMarketingManagerQualifiedOrders(node.user.getId()))
                .directChildCount((int) context.childrenMap.getOrDefault(node.user.getId(), List.of()).stream()
                    .filter(this::isVisibleTeamRole).count())
                .peerManagerStop(node.peerManagerStop)
                .build())
            .toList();
        Page<AppManagerTeamMemberVO> result = new Page<>(current, size, filtered.size());
        result.setRecords(records);
        return result;
    }

    /**
     * 从主管直属成员开始广度遍历。遇到另一名有效营销主管时保留该成员，但不再把其后代加入结果，
     * 从数据源层落实“平级本人可见、下级截止”，避免前端筛选后意外越过截流点。
     */
    private List<ManagedMemberNode> collectManagedMembers(Long managerUserId, TeamContext context) {
        ArrayDeque<ManagedMemberNode> queue = new ArrayDeque<>();
        for (DistUser direct : context.childrenMap.getOrDefault(managerUserId, List.of())) {
            queue.add(new ManagedMemberNode(direct, 1, direct.getId(), false));
        }
        Set<Long> visited = new HashSet<>();
        List<ManagedMemberNode> result = new ArrayList<>();
        while (!queue.isEmpty()) {
            ManagedMemberNode node = queue.poll();
            DistUser user = node.user;
            if (user == null || user.getId() == null || node.depth > 256 || !visited.add(user.getId())) {
                continue;
            }
            boolean peerStop = marketingManagerTeamRuleService.isEffectiveManager(
                user, context.roleMap.get(user.getId()));
            if (isVisibleTeamRole(user)) {
                result.add(new ManagedMemberNode(user, node.depth, node.directBranchUserId, peerStop));
            }
            if (peerStop) {
                continue;
            }
            for (DistUser child : context.childrenMap.getOrDefault(user.getId(), List.of())) {
                queue.add(new ManagedMemberNode(child, node.depth + 1, node.directBranchUserId, false));
            }
        }
        return result;
    }

    private boolean isVisibleTeamRole(DistUser user) {
        return user != null && (user.getRoleType() == DistUserRoleType.OWNER
            || user.getRoleType() == DistUserRoleType.SALESMAN);
    }

    private boolean matchesDepth(int depth, String scope) {
        return scope == null || scope.isEmpty() || "all".equals(scope)
            || ("direct".equals(scope) && depth == 1)
            || ("second".equals(scope) && depth == 2)
            || ("deep".equals(scope) && depth >= 3);
    }

    private AppReferralManagerVO.PromotionProgressVO buildPromotionProgress(int orderCount,
                                                                             int targetCount,
                                                                             boolean storeApproved,
                                                                             boolean effectiveEmployment) {
        return AppReferralManagerVO.PromotionProgressVO.builder()
            .step1Reached(orderCount >= targetCount)
            // step2Signed 只为旧客户端兼容，值已改为“门店审核通过”，不再表示合同状态。
            .step2Signed(effectiveEmployment)
            .step2StoreApproved(storeApproved)
            .step3ContractSigned(effectiveEmployment)
            .step3Effective(effectiveEmployment)
            .build();
    }

    /** 查询页顺带修复资格缓存，使“我的”页和后续合同流程看到同一进度。 */
    private DistUserRole syncManagerQualificationCache(Long userId, DistUserRole role,
                                                       int orderCount, int targetCount) {
        if (role == null) {
            role = new DistUserRole();
            role.setUserId(userId);
            role.setMgrOrderCount(orderCount);
            role.setMgrTargetCount(targetCount);
            role.setMgrStatus(orderCount >= targetCount ? "qualified" : "not_qualified");
            distUserRoleService.save(role);
            return role;
        }
        boolean countChanged = role.getMgrOrderCount() == null || role.getMgrOrderCount() != orderCount;
        boolean effective = isEffectiveManager(role);
        String currentStatus = role.getMgrStatus();
        String expectedStatus = currentStatus;
        if (orderCount < targetCount) {
            expectedStatus = "not_qualified";
        } else if (currentStatus == null || currentStatus.isBlank()
                || "not_started".equals(currentStatus) || "not_qualified".equals(currentStatus)) {
            expectedStatus = "qualified";
        }
        boolean statusChanged = !effective && !expectedStatus.equals(role.getMgrStatus());
        if (countChanged || statusChanged) {
            role.setMgrOrderCount(orderCount);
            if (!effective) {
                role.setMgrStatus(expectedStatus);
            }
            distUserRoleService.updateManagerQualificationCache(
                userId, orderCount, targetCount, effective ? null : expectedStatus);
            role = distUserRoleService.getById(userId);
        }
        return role;
    }

    private int configuredManagerTarget() {
        DeliveryRuleConfigDTO config = deliveryRuleConfigService.getConfig();
        Integer configured = config == null ? null : config.getManagerTargetOrderCount();
        return configured == null || configured < 1 ? DEFAULT_MANAGER_TARGET_COUNT : configured;
    }

    private void assertMarketingManagerApplicantRole(DistUser user) {
        if (user.getRoleType() != DistUserRoleType.OWNER
                && user.getRoleType() != DistUserRoleType.SALESMAN) {
            throw new ServiceException("只有车主或业务员可以申请营销主管");
        }
    }

    private AppReferralManagerVO.PrimaryActionVO buildPrimaryAction(
            AppReferralManagerVO.PromotionProgressVO progress,
            AppMarketingManagerApplicationVO application) {
        if (!Boolean.TRUE.equals(progress.getStep1Reached())) {
            return AppReferralManagerVO.PrimaryActionVO.builder()
                .action("keep_promoting").text("继续推广").build();
        }
        String status = application == null ? null : application.getStatus();
        if (MarketingManagerOnboardingService.STATUS_PENDING_REVIEW.equals(status)) {
            return AppReferralManagerVO.PrimaryActionVO.builder()
                .action("wait_store_review").text("查看门店审核进度").build();
        }
        if (MarketingManagerOnboardingService.STATUS_PENDING_CONTRACT.equals(status)) {
            return AppReferralManagerVO.PrimaryActionVO.builder()
                .action("sign_contract").text("签署营销主管合同").build();
        }
        if (!Boolean.TRUE.equals(progress.getStep3Effective())) {
            return AppReferralManagerVO.PrimaryActionVO.builder()
                .action("choose_store").text("选择门店并提交申请").build();
        }
        return AppReferralManagerVO.PrimaryActionVO.builder()
            .action("manage_team").text("管理团队").build();
    }

    private AppManagerTeamOrderVO buildManagerTeamOrder(CarOrder order, Map<Long, DistUser> teamUserMap) {
        Long ownerUserId = order.getCustomerUserId() != null ? order.getCustomerUserId() : order.getUserId();
        DistUser owner = teamUserMap.get(ownerUserId);
        return AppManagerTeamOrderVO.builder()
            .orderId(order.getId())
            .orderNo(order.getOrderNo())
            .ownerName(owner == null ? "--" : defaultDisplay(owner.getUsername()))
            .paymentType(order.getPaymentType() == null ? null : order.getPaymentType().getValue())
            .orderStatus(order.getOrderStatus() == null ? null : order.getOrderStatus().getCode())
            .purchaseStage(order.getPurchaseStage())
            .totalAmountCents(order.getTotalAmount())
            .depositAmountCents(order.getDepositAmountCents())
            .depositPaidTime(order.getDepositPaidTime())
            .contractSignedTime(order.getContractSignedTime())
            .finalPaymentPaidTime(order.getFinalPaymentPaidTime())
            .deliveredTime(order.getDeliveredTime())
            .createTime(DateUtils.toLocalDateTime(order.getCreateTime()))
            .build();
    }

    private AppReferralIncomeVO.ProfileCardVO buildProfileCard(DistUser user, DistUserRole userRole,
                                                                boolean canPromote) {
        String distributorStatus = userRole != null && userRole.getDistributorStatus() != null
            ? userRole.getDistributorStatus().getCode().toLowerCase()
            : "inactive";
        return AppReferralIncomeVO.ProfileCardVO.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .promotionCode(canPromote ? defaultString(user.getPromotionCode()) : "")
            .distributorStatus(distributorStatus)
            .ownerType(userRole != null && userRole.getOwnerType() != null
                ? userRole.getOwnerType().getCode() : "good_credit_delivered")
            .build();
    }

    /**
     * V2 结清进度使用权益服务算出的可用额度；历史规则继续按有效推荐记录计数，兼容旧奖励数据。
     */
    private AppReferralIncomeVO.MilestoneProgressVO buildMilestoneProgress(Long distUserId,
                                                                           DistReferralReward reward,
                                                                           RewardRule rule,
                                                                           DistUserRole userRole,
                                                                           DistLoanReferralBenefitServiceImpl.BenefitOverview benefitOverview,
                                                                           int validReferralCount) {
        boolean v2 = userRole != null && OwnerReferralV2RuleService.RULE_VERSION.equals(
            userRole.getReferralRuleVersion());
        if (v2) {
            int target = userRole.getReferralMilestoneTarget() == null
                ? DEFAULT_MILESTONE_TARGET : userRole.getReferralMilestoneTarget();
            int availableCount = Math.max(0, benefitOverview.validMilestoneCount() == null
                ? 0 : benefitOverview.validMilestoneCount());
            String settlementStatus = benefitOverview.settlementStatus();
            boolean legacyClaimed = reward != null
                && Integer.valueOf(1).equals(reward.getMilestoneClaimed());
            String claimStatus = legacyClaimed ? "claimed"
                : settlementStatus == null
                    ? (availableCount >= target ? "processing" : "pending")
                    : switch (settlementStatus) {
                        case "payment_confirmed" -> "claimed";
                        case "recovery" -> "recovery";
                        case "cancelled" -> "pending";
                        default -> "processing";
                    };
            return AppReferralIncomeVO.MilestoneProgressVO.builder()
                .currentCount(availableCount)
                .targetCount(target)
                .claimStatus(claimStatus)
                .milestoneType("clear_loan")
                .carPriceLimitCents(userRole.getReferralCarPriceLimitCents())
                .usedOnce(legacyClaimed || "payment_confirmed".equals(settlementStatus)
                    || "recovery".equals(settlementStatus))
                .canApplySettlement(availableCount >= target
                    && !Boolean.TRUE.equals(benefitOverview.settlementLifetimeUsed())
                    && (settlementStatus == null || List.of("rejected", "cancelled").contains(settlementStatus)))
                .postMilestoneMode("continue")
                .build();
        }
        // 汇总值缺失时直接查询全部事实记录，不能使用页面最近 20 条列表推导累计进度。
        int currentCount = validReferralCount;
        int targetCount = rule.milestoneTarget;
        boolean reached = currentCount >= targetCount;
        Integer milestoneClaimed = reward != null ? reward.getMilestoneClaimed() : null;
        String claimStatus = reached ? (Integer.valueOf(1).equals(milestoneClaimed) ? "claimed" : "claimable") : "pending";
        return AppReferralIncomeVO.MilestoneProgressVO.builder()
            .currentCount(currentCount)
            .targetCount(targetCount)
            .claimStatus(claimStatus)
            .milestoneType(reward != null ? defaultString(reward.getMilestoneType()) : "")
            .carPriceLimitCents(reward != null ? reward.getCarPriceLimit() : null)
            .usedOnce(reward != null && Integer.valueOf(1).equals(reward.getMilestoneUsedOnce()))
            .postMilestoneMode(reward != null ? defaultString(reward.getPostMilestoneMode()) : "")
            .build();
    }

    /**
     * 推广卡沿用有效车辆推荐关系数；V2贷款结清里程碑改用权益服务计算的可用额度，
     * 会扣除已申请或已完成月供抵扣的订单，避免同一笔推荐权益同时抵月供和结清贷款。
     */
    private AppReferralIncomeVO.PromotionProgressVO buildPromotionProgress(
            Long distUserId,
            DistUserRole userRole,
            RewardRule rule,
            DistLoanReferralBenefitServiceImpl.BenefitOverview benefitOverview) {
        int referralCount = countValidVehicleReferrals(distUserId);
        int target = userRole != null && userRole.getReferralMilestoneTarget() != null
            ? userRole.getReferralMilestoneTarget()
            : rule.milestoneTarget;
        if (target <= 0) target = DEFAULT_MILESTONE_TARGET;
        return AppReferralIncomeVO.PromotionProgressVO.builder()
            .referralCount(referralCount)
            // 兼容旧客户端字段：当前里程碑口径已统一为有效车辆推荐数。
            .deliveredCount(referralCount)
            .targetCount(target)
            .referralProgressPercent(progressPercent(referralCount, target))
            .milestoneProgressPercent(progressPercent(referralCount, target))
            .build();
    }

    private int progressPercent(int current, int target) {
        if (target <= 0) return 0;
        long percent = Math.round((double) Math.max(current, 0) * 100D / target);
        return (int) Math.min(100L, Math.max(0L, percent));
    }

    private AppReferralIncomeVO.LoanBenefitStatusVO buildLoanBenefitStatus(
            DistLoanReferralBenefitServiceImpl.BenefitOverview overview) {
        return AppReferralIncomeVO.LoanBenefitStatusVO.builder()
            .activeLoanOrderId(overview.activeLoanOrderId())
            .activeLoanInstitution(overview.activeLoanInstitution())
            .remainingPrincipalCents(overview.remainingPrincipalCents())
            .pendingDeliveryBenefits(overview.pendingDeliveryBenefits())
            .claimableBenefits(overview.claimableBenefits())
            .reviewPendingBenefits(overview.reviewPendingBenefits())
            .financePendingBenefits(overview.financePendingBenefits())
            .validMilestoneCount(overview.validMilestoneCount())
            .occupiedMonthlyOffsetCount(overview.occupiedMonthlyOffsetCount())
            .settlementCaseId(overview.settlementCaseId())
            .settlementStatus(overview.settlementStatus())
            .settlementLifetimeUsed(overview.settlementLifetimeUsed())
            .build();
    }

    private AppReferralIncomeVO.CarRewardRuleVO buildCarRewardRule(RewardRule rule) {
        // 奖励规则由统一配置服务解析，配置缺失时 RewardRule 已回退到 2000 + 3000 元默认值。
        return AppReferralIncomeVO.CarRewardRuleVO.builder()
            .singleTotalCents(rule.singleTotalCents)
            .orderPayCents(rule.orderPayCents)
            .deliverySupplementCents(rule.deliverySupplement)
            .orderPayDelayHours(rule.orderPayDelayHrs)
            .deliveryDelayDays(rule.deliveryDelayDays)
            .build();
    }

    private AppReferralIncomeVO.StoreRewardRuleVO buildStoreRewardRule(Long distUserId,
                                                                       DistReferralReward reward,
                                                                       RewardRule rule) {
        int storeReferredCnt = firstNonNull(reward != null ? reward.getStoreReferredCnt() : null,
            countSignedStores(distUserId));
        return AppReferralIncomeVO.StoreRewardRuleVO.builder()
            .storeReferralBonusCents(rule.storeReferralBonus)
            .storeReferredCount(storeReferredCnt)
            .build();
    }

    /**
     * 把推荐购车和推荐门店两类记录统一成同一种原始数据结构。
     */
    private AppReferralIncomeVO.ReferralRecordVO buildReferralRecord(DistReferralRecord record, RewardRule rule) {
        String status = distReferralRecordService.resolveBusinessStatus(record);
        boolean storeRecord = REFERRAL_TYPE_STORE.equals(record.getReferralType());
        boolean fixedCommission = "FIXED_COMMISSION".equals(record.getRewardMode());
        long orderBonus = valueOrDefault(record.getOrderBonusCents(), rule.orderPayCents);
        long deliveryBonus = valueOrDefault(record.getDeliveryBonusCents(), rule.deliverySupplement);
        long storeBonus = valueOrDefault(record.getTotalBonusCents(), rule.storeReferralBonus);
        FixedCommissionProjection fixedProjection = fixedCommission ? fixedCommissionProjection(record) : null;
        String targetName = storeRecord ? record.getStoreName() : record.getCarModelName();
        DistLoanReferralBenefit benefit = !storeRecord && record.getOrderId() != null
            ? loanReferralBenefitService.findV2Benefit(record.getOrderId()) : null;
        Map<String, Long> rewardByStatus = directRewardByStatus(record);
        // 门店与购车奖励字段不同，非当前类型的金额保持 null，避免客户端把门店记录误当购车奖励展示。
        return AppReferralIncomeVO.ReferralRecordVO.builder()
            .id(record.getId())
            .referralType(record.getReferralType())
            .refereeName(defaultDisplay(record.getRefereeName()))
            .targetName(defaultDisplay(targetName))
            .orderId(record.getOrderId())
            .orderNo(record.getOrderNo())
            .status(status)
            .orderBonusCents(storeRecord || fixedCommission ? null : orderBonus)
            .orderBonusPaid(storeRecord || fixedCommission ? null : Integer.valueOf(1).equals(record.getOrderBonusPaid()))
            .deliveryBonusCents(storeRecord || fixedCommission ? null : deliveryBonus)
            .deliveryBonusPaid(storeRecord || fixedCommission ? null : Integer.valueOf(1).equals(record.getDeliveryBonusPaid()))
            .totalBonusCents(storeRecord ? storeBonus : fixedCommission
                ? fixedProjection.totalAmountCents()
                : valueOrDefault(record.getTotalBonusCents(), orderBonus + deliveryBonus))
            .pendingRewardCents(storeRecord ? null : fixedCommission
                ? fixedProjection.pendingAmountCents() : rewardByStatus.getOrDefault("pending", 0L))
            .withdrawableRewardCents(storeRecord ? null : fixedCommission
                ? fixedProjection.withdrawableAmountCents() : rewardByStatus.getOrDefault("available", 0L))
            .settledRewardCents(storeRecord ? null : fixedCommission
                ? fixedProjection.settledAmountCents() : rewardByStatus.getOrDefault("settled", 0L))
            // 钱包入账只代表已经有可申请提现的余额，不表示平台已向用户实际付款。
            .bonusPaid(fixedCommission ? false : Integer.valueOf(1).equals(record.getBonusPaid()))
            .storeBonusCents(storeRecord ? storeBonus : null)
            .settleStatus(fixedCommission ? fixedProjection.settleStatus() : defaultString(record.getSettleStatus()))
            .rewardMode(record.getRewardMode())
            .ruleVersion(record.getRuleVersion())
            .benefitStatus(benefit == null ? null : benefit.getBenefitStatus())
            .canApplyMonthlyOffset(benefit != null
                && IDistLoanReferralBenefitService.STATUS_CLAIMABLE.equals(benefit.getBenefitStatus()))
            .benefitRejectReason(benefit == null ? null : benefit.getRejectReason())
            .build();
    }

    private FixedCommissionProjection fixedCommissionProjection(DistReferralRecord record) {
        long frozenAmount = value(record.getTotalBonusCents());
        if ("review_required".equals(record.getSettleStatus())) {
            return new FixedCommissionProjection(frozenAmount, 0L, 0L, 0L, "review_required");
        }
        String recordedStatus = defaultString(record.getSettleStatus());
        if (Set.of("reversed", "cancelled").contains(recordedStatus)
            || STATUS_CANCELLED.equals(record.getStatus())) {
            return new FixedCommissionProjection(frozenAmount, 0L, 0L, 0L, recordedStatus);
        }
        if (incomeAllocationMapper == null || financeLedgerMapper == null
            || record.getOrderId() == null || record.getReferrerId() == null) {
            return new FixedCommissionProjection(frozenAmount,
                "completed".equals(record.getStatus()) ? 0L : frozenAmount, 0L, 0L,
                defaultString(record.getSettleStatus()));
        }
        String benefitType = "store".equals(record.getReferrerRoleSnapshot()) ? "store_direct" : "salesman_direct";
        DistIncomeAllocation allocation = incomeAllocationMapper.selectOne(new LambdaQueryWrapper<DistIncomeAllocation>()
            .eq(DistIncomeAllocation::getOrderId, record.getOrderId())
            .eq(DistIncomeAllocation::getBeneficiaryUserId, record.getReferrerId())
            .eq(DistIncomeAllocation::getBenefitType, benefitType)
            .ne(DistIncomeAllocation::getAllocationStatus, "reversed")
            .orderByDesc(DistIncomeAllocation::getId)
            .last("LIMIT 1"));
        if (allocation == null) {
            return new FixedCommissionProjection(frozenAmount,
                "completed".equals(record.getStatus()) ? 0L : frozenAmount, 0L, 0L,
                defaultString(record.getSettleStatus()));
        }
        DistFinanceLedger ledger = allocation.getLedgerId() == null
            ? null : financeLedgerMapper.selectById(allocation.getLedgerId());
        if (ledger == null) {
            boolean pending = "pending".equals(allocation.getAllocationStatus());
            return new FixedCommissionProjection(value(allocation.getAdjustedAmountCents()),
                pending ? value(allocation.getAdjustedAmountCents()) : 0L, 0L, 0L,
                pending ? "pending" : "available");
        }
        if ("pending".equals(ledger.getLedgerStatus())) {
            return new FixedCommissionProjection(value(allocation.getAdjustedAmountCents()),
                value(allocation.getAdjustedAmountCents()), 0L, 0L, "pending");
        }
        if ("settled".equals(ledger.getLedgerStatus())) {
            long net = value(ledger.getAmountCents());
            if (ledger.getSettlementId() != null && financeSettlementMapper != null) {
                DistFinanceSettlement settlement = financeSettlementMapper.selectById(ledger.getSettlementId());
                if (settlement != null && settlement.getNetAmountCents() != null) {
                    net = settlement.getNetAmountCents();
                }
            }
            // 税后净额只进入可提现字段，不能同时计入“已结算”字段造成 App 展示重复金额。
            return new FixedCommissionProjection(value(allocation.getAdjustedAmountCents()), 0L, net, 0L, "settled");
        }
        return new FixedCommissionProjection(value(allocation.getAdjustedAmountCents()), 0L, 0L, 0L,
            "available".equals(ledger.getLedgerStatus()) || "settling".equals(ledger.getLedgerStatus())
                ? "available" : defaultString(record.getSettleStatus()));
    }

    private long value(Long amount) {
        return amount == null ? 0L : amount;
    }

    private record FixedCommissionProjection(long totalAmountCents, long pendingAmountCents,
                                             long withdrawableAmountCents, long settledAmountCents,
                                             String settleStatus) { }

    private Map<String, Long> directRewardByStatus(DistReferralRecord record) {
        if (record == null || record.getId() == null || REFERRAL_TYPE_STORE.equals(record.getReferralType())) {
            return Map.of();
        }
        return distReferralIncomeDetailService.list(new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getReferralRecordId, record.getId())
                .in(DistReferralIncomeDetail::getIncomeType,
                    "car_order_bonus", "car_delivery_bonus", "debt_recovery")
                .in(DistReferralIncomeDetail::getIncomeStatus, "pending", "available", "settled"))
            .stream().collect(Collectors.groupingBy(DistReferralIncomeDetail::getIncomeStatus,
                Collectors.summingLong(item -> item.getAmountCents() == null ? 0L : item.getAmountCents())));
    }

    private int countReferralRecords(Long distUserId) {
        return safeCount(distReferralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)));
    }

    private int countCarReferralRecords(Long distUserId) {
        return distReferralRecordService.countValidVehicleReferrals(distUserId);
    }

    private int countValidVehicleReferrals(Long distUserId) {
        return distReferralRecordService.countValidVehicleReferrals(distUserId);
    }

    private int countDeliveredCars(Long distUserId) {
        return safeCount(distReferralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)
            .eq(DistReferralRecord::getReferralType, REFERRAL_TYPE_CAR)
            .and(wrapper -> wrapper.ne(DistReferralRecord::getStatus, STATUS_CANCELLED)
                .or().isNull(DistReferralRecord::getStatus))
            .and(wrapper -> wrapper.in(DistReferralRecord::getStatus, "delivered", "completed")
                .or().eq(DistReferralRecord::getDeliveryBonusPaid, 1))));
    }

    private int countSignedStores(Long distUserId) {
        return safeCount(distReferralRecordService.count(new LambdaQueryWrapper<DistReferralRecord>()
            .eq(DistReferralRecord::getReferrerId, distUserId)
            .eq(DistReferralRecord::getReferralType, REFERRAL_TYPE_STORE)
            .eq(DistReferralRecord::getStoreSigned, 1)
            .and(wrapper -> wrapper.ne(DistReferralRecord::getStatus, STATUS_CANCELLED)
                .or().isNull(DistReferralRecord::getStatus))));
    }

    private int safeCount(long count) {
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    private void validateReferralStage(String stage) {
        if (isNotBlank(stage)
            && !REFERRAL_STAGE_PENDING.equals(stage)
            && !REFERRAL_STAGE_COMPLETED.equals(stage)) {
            throw new ServiceException("推荐记录阶段参数无效");
        }
    }

    private AppReferralManagerVO.ManagerCardVO buildManagerCard(DistUserRole currentRole,
                                                                String mgrStatus,
                                                                int mgrOrderCount,
                                                                int mgrTargetCount,
                                                                boolean contractSigned,
                                                                long managerBonusCents,
                                                                boolean effective) {
        return AppReferralManagerVO.ManagerCardVO.builder()
            .isMarketingMgr(currentRole != null && Boolean.TRUE.equals(currentRole.getIsMarketingMgr()))
            .mgrStatus(mgrStatus)
            .mgrOrderCount(mgrOrderCount)
            .mgrTargetCount(mgrTargetCount)
            .contractSigned(contractSigned)
            .managerBonusCents(managerBonusCents)
            .effective(effective)
            .build();
    }

    private AppReferralManagerVO.TeamOverviewVO buildTeamOverview(Long distUserId,
                                                                  DistReferralReward reward,
                                                                  long monthlyManagerBonusCents,
                                                                  TeamContext teamContext) {
        return AppReferralManagerVO.TeamOverviewVO.builder()
            .monthlyManagerBonusCents(monthlyManagerBonusCents)
            .teamTotalCount(resolveTeamTotalCount(reward, teamContext))
            .directTeamCount(resolveDirectTeamCount(reward, teamContext.directMembers))
            .rewardEligibleCount(marketingManagerTeamRuleService.countRewardEligibleMembers(
                distUserId, teamContext.userMap, teamContext.childrenMap, teamContext.roleMap))
            .build();
    }

    /**
     * 按直属分支返回本月真实管理奖，同时标记平级主管截流点。
     */
    private List<AppReferralManagerVO.TeamMemberVO> buildTeamMemberList(TeamContext teamContext,
                                                                        Map<Long, Long> monthlyBranchCents) {
        if (teamContext.directMembers.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Integer> descendantCountCache = new HashMap<>();
        List<AppReferralManagerVO.TeamMemberVO> list = new ArrayList<>();
        for (DistUser member : teamContext.directMembers) {
            DistUserRole memberRole = teamContext.roleMap.get(member.getId());
            boolean selfPeerManagerStop = marketingManagerTeamRuleService.isEffectiveManager(member, memberRole);
            int subTeamCount = countDescendants(member.getId(), teamContext.childrenMap, descendantCountCache);
            long branchRewardCents = monthlyBranchCents.getOrDefault(member.getId(), 0L);

            list.add(AppReferralManagerVO.TeamMemberVO.builder()
                .userId(member.getId())
                .username(defaultDisplay(member.getUsername()))
                .avatar(member.getAvatar())
                .roleType(member.getRoleType() != null ? member.getRoleType().getCode() : "")
                .mgrOrderCount(memberRole != null && memberRole.getMgrOrderCount() != null ? memberRole.getMgrOrderCount() : 0)
                .subTeamCount(subTeamCount)
                .branchRewardCents(branchRewardCents)
                .branchMonthlyManagerBonusCents(branchRewardCents)
                .peerManagerStop(selfPeerManagerStop)
                .build());
        }

        list.sort(Comparator
            .comparing(AppReferralManagerVO.TeamMemberVO::getBranchRewardCents, Comparator.nullsFirst(Comparator.reverseOrder()))
            .thenComparing(AppReferralManagerVO.TeamMemberVO::getUserId, Comparator.nullsLast(Comparator.naturalOrder())));
        return list;
    }

    /**
     * 构建团队上下文快照，集中缓存子树成员、父子关系、角色记录和树表统计结果，供多个卡片复用。
     */
    private TeamContext buildTeamContext(Long distUserId) {
        List<DistUser> subtreeUsers = listSubtreeUsersByReferrer(distUserId);
        // 先把子树成员整理成多种索引结构，后面算直属成员、下级数量和奖励都能直接复用。
        Map<Long, DistUser> userMap = subtreeUsers.stream()
            .collect(Collectors.toMap(DistUser::getId, user -> user, (left, right) -> left, LinkedHashMap::new));
        Map<Long, List<DistUser>> childrenMap = subtreeUsers.stream()
            .collect(Collectors.groupingBy(DistUser::getReferrerId, LinkedHashMap::new, Collectors.toList()));
        List<DistUser> directMembers = new ArrayList<>(childrenMap.getOrDefault(distUserId, Collections.emptyList()));
        directMembers.sort(Comparator.comparing(DistUser::getId, Comparator.nullsLast(Comparator.naturalOrder())));

        Map<Long, DistUserRole> roleMap = Collections.emptyMap();
        if (!userMap.isEmpty()) {
            List<Long> userIds = new ArrayList<>(userMap.keySet());
            roleMap = distUserRoleService.list(new LambdaQueryWrapper<DistUserRole>().in(DistUserRole::getUserId, userIds))
                .stream()
                .collect(Collectors.toMap(DistUserRole::getUserId, role -> role, (left, right) -> left));
        }

        // 闭包表仍保留在上下文中供兼容查询使用；人数展示统一以本次实时推荐树为准，
        // 避免闭包表或旧汇总字段和页面分支列表出现不一致。
        List<DistReferralTeamTree> teamTreeList = distReferralTeamTreeMapper.selectList(
            new LambdaQueryWrapper<DistReferralTeamTree>()
                .eq(DistReferralTeamTree::getAncestorUserId, distUserId)
        );

        return new TeamContext(userMap, childrenMap, directMembers, roleMap, teamTreeList != null ? teamTreeList : Collections.emptyList());
    }

    /**
     * 以广度优先方式遍历推荐树，保证所有后代成员只收集一次，也便于分层批量查询。
     */
    private List<DistUser> listSubtreeUsersByReferrer(Long rootUserId) {
        List<DistUser> result = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        visited.add(rootUserId);

        ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(rootUserId);
        while (!queue.isEmpty()) {
            List<Long> currentLevel = new ArrayList<>();
            // 一次性取出当前层所有节点，后面可以用 in 查询批量拉下一层。
            while (!queue.isEmpty()) {
                currentLevel.add(queue.poll());
            }

            List<DistUser> children = distUserService.list(
                new LambdaQueryWrapper<DistUser>().in(DistUser::getReferrerId, currentLevel)
            );
            if (children == null || children.isEmpty()) {
                continue;
            }

            for (DistUser child : children) {
                // visited 用来防御脏数据导致的重复边或环路，保证每个成员只入队一次。
                if (child.getId() == null || !visited.add(child.getId())) {
                    continue;
                }
                result.add(child);
                queue.add(child.getId());
            }
        }
        return result;
    }

    private int resolveTeamTotalCount(DistReferralReward reward, TeamContext teamContext) {
        // 团队概览和直属分支列表都来自本次请求构建的实时推荐树；历史汇总字段可能因旧事件
        // 未消费而停留在 0，不能用它覆盖已经查出的成员，避免出现“有分支但团队人数为 0”。
        if (!teamContext.userMap.isEmpty()) {
            return teamContext.userMap.size();
        }
        // 只有实时树确实没有任何记录时才保留旧字段兜底，兼容尚未回填闭包表的历史账号。
        if (reward != null && reward.getAllTeamCnt() != null) {
            return reward.getAllTeamCnt();
        }
        return 0;
    }

    private int resolveDirectTeamCount(DistReferralReward reward, List<DistUser> directMembers) {
        if (reward != null && reward.getDirectTeamCnt() != null) {
            return reward.getDirectTeamCnt();
        }
        return directMembers.size();
    }

    /**
     * 汇总本月经理奖励收入，并按“可用时间 / 结算时间 / 创建时间”的不同口径判断是否归属本月。
     */
    private MonthlyManagerBonusContext buildMonthlyManagerBonusContext(Long distUserId, TeamContext teamContext) {
        List<DistReferralIncomeDetail> details = distReferralIncomeDetailService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, distUserId)
                .eq(DistReferralIncomeDetail::getIncomeType, MANAGER_BONUS_TYPE)
                .in(DistReferralIncomeDetail::getIncomeStatus, INCOME_STATUS_AVAILABLE, INCOME_STATUS_SETTLED)
        );
        if (details == null || details.isEmpty()) {
            return new MonthlyManagerBonusContext(0L, Collections.emptyMap());
        }

        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        LocalDateTime nextMonthStart = monthStart.plusMonths(1);
        long total = 0L;
        Map<Long, Long> branchCents = new HashMap<>();
        for (DistReferralIncomeDetail detail : details) {
            // 同一类奖励在不同状态下生效时间不同，所以要交给统一方法按状态挑时间字段。
            if (isInCurrentMonth(detail, monthStart, nextMonthStart)) {
                long amountCents = valueOrDefault(detail.getAmountCents(), 0L);
                Long directBranchUserId = marketingManagerTeamRuleService.resolveDirectBranchUserId(
                    detail.getSourceUserId(), distUserId, teamContext.userMap);
                if (directBranchUserId != null) {
                    // 旧门店主主管机制可能留下无法归入当前推广团队的历史流水。
                    // 流水本身继续保留在收益账本，但主管团队页只统计能够归属直属分支的金额，
                    // 从而保证页面总额与各分支合计严格一致，也不把旧收益错误摊给现有成员。
                    total += amountCents;
                    branchCents.merge(directBranchUserId, amountCents, Long::sum);
                }
            }
        }
        return new MonthlyManagerBonusContext(total, branchCents);
    }

    private boolean isInCurrentMonth(DistReferralIncomeDetail detail, LocalDateTime monthStart, LocalDateTime nextMonthStart) {
        if (INCOME_STATUS_AVAILABLE.equals(detail.getIncomeStatus()) && isBetween(detail.getAvailableTime(), monthStart, nextMonthStart)) {
            return true;
        }
        if (INCOME_STATUS_SETTLED.equals(detail.getIncomeStatus()) && isBetween(detail.getSettledTime(), monthStart, nextMonthStart)) {
            return true;
        }
        return isBetween(DateUtils.toLocalDateTime(detail.getCreateTime()), monthStart, nextMonthStart);
    }

    private boolean isBetween(LocalDateTime value, LocalDateTime start, LocalDateTime end) {
        return value != null && !value.isBefore(start) && value.isBefore(end);
    }

    private int countDescendants(Long userId,
                                 Map<Long, List<DistUser>> childrenMap,
                                 Map<Long, Integer> cache) {
        Integer cached = cache.get(userId);
        if (cached != null) {
            return cached;
        }
        int count = 0;
        for (DistUser child : childrenMap.getOrDefault(userId, Collections.emptyList())) {
            count += 1 + countDescendants(child.getId(), childrenMap, cache);
        }
        cache.put(userId, count);
        return count;
    }

    /**
     * 资格缓存只认主管标记和 effective 状态，合同字段不再代表营销主管已生效。
     */
    private boolean isEffectiveManager(DistUserRole role) {
        return role != null
            && Boolean.TRUE.equals(role.getIsMarketingMgr())
            && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus());
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value != null ? value : defaultValue;
    }

    private int firstNonNull(Integer value, int defaultValue) {
        return value != null ? value : defaultValue;
    }

    private String defaultDisplay(String value) {
        return isNotBlank(value) ? value : "--";
    }

    /**
     * 奖励规则快照：金额来自当前生效的系统配置，里程碑目标和到账延迟沿用用户汇总表配置。
     */
    private static class RewardRule {
        private final long singleTotalCents;
        private final long orderPayCents;
        private final long deliverySupplement;
        private final long storeReferralBonus;
        private final int milestoneTarget;
        private final int orderPayDelayHrs;
        private final int deliveryDelayDays;

        private RewardRule(long singleTotalCents,
                           long orderPayCents,
                           long deliverySupplement,
                           long storeReferralBonus,
                           int milestoneTarget,
                           int orderPayDelayHrs,
                           int deliveryDelayDays) {
            this.singleTotalCents = singleTotalCents;
            this.orderPayCents = orderPayCents;
            this.deliverySupplement = deliverySupplement;
            this.storeReferralBonus = storeReferralBonus;
            this.milestoneTarget = milestoneTarget;
            this.orderPayDelayHrs = orderPayDelayHrs;
            this.deliveryDelayDays = deliveryDelayDays;
        }

        private static RewardRule from(DistReferralReward reward, OwnerReferralRewardRuleVO ownerReferralRewardRule) {
            long orderPayCents = effectiveCents(
                ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralOrderRewardCents() : null,
                DEFAULT_ORDER_PAY_CENTS
            );
            long deliverySupplement = effectiveCents(
                ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralDeliveryRewardCents() : null,
                DEFAULT_DELIVERY_SUPPLEMENT_CENTS
            );
            long singleTotalCents = effectiveCents(
                ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralSingleTotalRewardCents() : null,
                orderPayCents + deliverySupplement
            );
            long storeReferralBonus = effectiveCents(
                ownerReferralRewardRule != null ? ownerReferralRewardRule.getReferralStoreRewardCents() : null,
                DEFAULT_STORE_REFERRAL_BONUS_CENTS
            );
            return new RewardRule(
                singleTotalCents,
                orderPayCents,
                deliverySupplement,
                storeReferralBonus,
                reward != null && reward.getMilestoneTarget() != null ? reward.getMilestoneTarget() : DEFAULT_MILESTONE_TARGET,
                reward != null && reward.getOrderPayDelayHrs() != null ? reward.getOrderPayDelayHrs() : DEFAULT_ORDER_PAY_DELAY_HRS,
                reward != null && reward.getDeliveryDelayDays() != null ? reward.getDeliveryDelayDays() : DEFAULT_DELIVERY_DELAY_DAYS
            );
        }

        private static long effectiveCents(Long value, long defaultValue) {
            return value != null && value >= 0 ? value : defaultValue;
        }
    }

    /**
     * 经理页多个模块共享的团队图谱快照，避免重复查树、查角色、查统计。
     */
    private static class TeamContext {
        private final Map<Long, DistUser> userMap;
        private final Map<Long, List<DistUser>> childrenMap;
        private final List<DistUser> directMembers;
        private final Map<Long, DistUserRole> roleMap;
        private final List<DistReferralTeamTree> teamTreeList;

        private TeamContext(Map<Long, DistUser> userMap,
                            Map<Long, List<DistUser>> childrenMap,
                            List<DistUser> directMembers,
                            Map<Long, DistUserRole> roleMap,
                            List<DistReferralTeamTree> teamTreeList) {
            this.userMap = userMap;
            this.childrenMap = childrenMap;
            this.directMembers = directMembers;
            this.roleMap = roleMap;
            this.teamTreeList = teamTreeList;
        }
    }

    private static class ManagedMemberNode {
        private final DistUser user;
        private final int depth;
        private final Long directBranchUserId;
        private final boolean peerManagerStop;

        private ManagedMemberNode(DistUser user, int depth, Long directBranchUserId, boolean peerManagerStop) {
            this.user = user;
            this.depth = depth;
            this.directBranchUserId = directBranchUserId;
            this.peerManagerStop = peerManagerStop;
        }
    }

    private static class MonthlyManagerBonusContext {
        private final long totalCents;
        private final Map<Long, Long> branchCents;

        private MonthlyManagerBonusContext(long totalCents, Map<Long, Long> branchCents) {
            this.totalCents = totalCents;
            this.branchCents = branchCents;
        }
    }
}
