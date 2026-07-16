package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.backend.entity.domain.DistReferralRecord;
import com.ruoyi.backend.entity.domain.DistReferralReward;
import com.ruoyi.backend.entity.domain.DistReferralTeamTree;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistUserRole;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.backend.mapper.DistReferralRewardMapper;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralIncomeDetailService;
import com.ruoyi.backend.service.IDistReferralRecordService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IDistReferralTeamTreeService;
import com.ruoyi.backend.service.IDistUserRoleService;
import com.ruoyi.backend.service.IDistUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistReferralRewardServiceImpl extends ServiceImpl<DistReferralRewardMapper, DistReferralReward> implements IDistReferralRewardService {

    private static final long DEFAULT_SINGLE_TOTAL_CENTS = 500_000L;
    private static final long DEFAULT_ORDER_PAY_CENTS = 200_000L;
    private static final long DEFAULT_DELIVERY_SUPPLEMENT_CENTS = 300_000L;
    private static final long DEFAULT_STORE_REFERRAL_BONUS_CENTS = 1_000_000L;
    private static final int DEFAULT_MILESTONE_TARGET = 10;
    private static final int DEFAULT_ORDER_PAY_DELAY_HRS = 24;
    private static final int DEFAULT_DELIVERY_DELAY_DAYS = 3;
    private static final String REFERRAL_TYPE_CAR = "car";
    private static final String REFERRAL_TYPE_STORE = "store";
    private static final String STATUS_CANCELLED = "cancelled";

    private static final long DEFAULT_MANAGER_BONUS_CENTS = 100_000L;
    private static final int DEFAULT_MANAGER_TARGET_COUNT = 3;
    private static final String MANAGER_BONUS_TYPE = "manager_bonus";
    private static final String MANAGER_STATUS_EFFECTIVE = "effective";
    private static final String MANAGER_STATUS_APPROVED = "approved";
    private static final String MANAGER_STATUS_APPLIED = "applied";
    private static final String INCOME_STATUS_AVAILABLE = "available";
    private static final String INCOME_STATUS_SETTLED = "settled";
    private static final String ACTION_CODE_CONTACT_STORE_SIGN = "contact_store_sign";

    private final IDistUserService distUserService;
    private final IDistUserRoleService distUserRoleService;
    private final IDistReferralRecordService distReferralRecordService;
    private final IDistReferralIncomeDetailService distReferralIncomeDetailService;
    private final IDistReferralTeamTreeService distReferralTeamTreeService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;

    /**
     * 组装车主推荐收益页，把奖励规则、最近推荐记录和分销身份状态统一拼成前端读模型。
     */
    @Override
    public AppReferralIncomeVO getIncomeInfo(Long distUserId) {
        DistUser user = distUserService.getById(distUserId);
        if (user == null) {
            return null;
        }

        // 收益页需要同时感知身份、奖励配置和推荐流水，三个来源缺一不可。
        DistUserRole userRole = distUserRoleService.getById(distUserId);
        DistReferralReward reward = getById(distUserId);
        List<DistReferralRecord> records = listReferralRecords(distUserId);

        RewardRule rule = RewardRule.from(reward, deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule());
        return AppReferralIncomeVO.builder()
            .profileCard(buildProfileCard(user, userRole))
            .ownerTypeTabs(buildOwnerTypeTabs(userRole))
            .milestoneProgress(buildMilestoneProgress(reward, records, rule))
            .carRewardRule(buildCarRewardRule(rule))
            .storeRewardRule(buildStoreRewardRule(reward, records, rule))
            .referralRecords(buildReferralRecords(records, rule))
            .shareAction(buildShareAction(user))
            .build();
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

        DistUserRole currentRole = distUserRoleService.getById(distUserId);
        DistReferralReward reward = getById(distUserId);
        TeamContext teamContext = buildTeamContext(distUserId);

        // 经理页的达标、签约和生效状态分散在角色记录里，这里先统一折算成页面所需布尔量。
        long managerBonusCents = valueOrDefault(reward != null ? reward.getManagerBonusCents() : null, DEFAULT_MANAGER_BONUS_CENTS);
        int mgrOrderCount = currentRole != null && currentRole.getMgrOrderCount() != null ? currentRole.getMgrOrderCount() : 0;
        int mgrTargetCount = currentRole != null && currentRole.getMgrTargetCount() != null
            ? currentRole.getMgrTargetCount() : DEFAULT_MANAGER_TARGET_COUNT;
        int contractSigned = currentRole != null && Boolean.TRUE.equals(currentRole.getContractSigned()) ? 1 : 0;
        String mgrStatus = currentRole != null && hasText(currentRole.getMgrStatus()) ? currentRole.getMgrStatus() : "not_started";
        boolean qualified = mgrOrderCount >= mgrTargetCount;
        boolean effective = isEffectiveManager(currentRole);
        long monthlyManagerBonusCents = calculateMonthlyManagerBonus(distUserId);

        return AppReferralManagerVO.builder()
            .managerCard(buildManagerCard(currentRole, mgrStatus, mgrOrderCount, mgrTargetCount, contractSigned, managerBonusCents, qualified, effective))
            .promotionProgress(buildPromotionProgress(qualified, contractSigned, effective))
            .teamOverview(buildTeamOverview(reward, managerBonusCents, monthlyManagerBonusCents, teamContext))
            .teamMemberList(buildTeamMemberList(teamContext, managerBonusCents))
            .primaryAction(buildPrimaryAction(effective))
            .build();
    }

    private AppReferralIncomeVO.ProfileCardVO buildProfileCard(DistUser user, DistUserRole userRole) {
        String distributorStatus = userRole != null && userRole.getDistributorStatus() != null
            ? userRole.getDistributorStatus().getCode().toLowerCase()
            : "inactive";
        String promotionCode = hasText(user.getPromotionCode()) ? user.getPromotionCode() : "";
        return AppReferralIncomeVO.ProfileCardVO.builder()
            .userId(user.getId())
            .username(user.getUsername())
            .promotionCode(promotionCode)
            .distributorStatus(distributorStatus)
            .statusText(resolveDistributorStatusText(distributorStatus))
            .effectiveText("推广码 " + defaultString(promotionCode) + " · " + resolveDistributorEffectiveText(distributorStatus))
            .description("下单支付定金后系统自动授予，资格长期有效，与车贷是否还清无关")
            .build();
    }

    private List<AppReferralIncomeVO.OwnerTypeTabVO> buildOwnerTypeTabs(DistUserRole userRole) {
        String ownerType = userRole != null && userRole.getOwnerType() != null && hasText(userRole.getOwnerType().getMessage())
            ? userRole.getOwnerType().getMessage()
            : "good_credit_delivered";
        return Arrays.asList(
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("good_credit_delivered")
                .title("好征信·提车")
                .description("每推荐 1 台成功交付，系统自动抵扣当月月供，贷款结清后可提现剩余奖励。")
                .selected("good_credit_delivered".equals(ownerType))
                .build(),
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("bad_credit_pending")
                .title("差征信·未提")
                .description("订单仍在流程中，奖励按下单与提车节点分段发放。")
                .selected("bad_credit_pending".equals(ownerType))
                .build(),
            AppReferralIncomeVO.OwnerTypeTabVO.builder()
                .code("pure_promotion")
                .title("纯推广")
                .description("不参与购车月供抵扣，奖励按平台规则到账或结算。")
                .selected("pure_promotion".equals(ownerType))
                .build()
        );
    }

    /**
     * 计算里程碑进度：优先使用已落库计数，缺失时回退到实时推荐记录，兼容初始化不完整的数据。
     */
    private AppReferralIncomeVO.MilestoneProgressVO buildMilestoneProgress(DistReferralReward reward,
                                                                           List<DistReferralRecord> records,
                                                                           RewardRule rule) {
        // 历史数据里可能还没把统计结果写回奖励表，所以这里保留“库值优先，实时兜底”的双轨策略。
        int currentCount = firstNonNull(reward != null ? reward.getCarDeliveredCnt() : null, countDeliveredCars(records));
        int targetCount = rule.milestoneTarget;
        int progressPercent = targetCount <= 0 ? 0 : Math.min(100, currentCount * 100 / targetCount);
        boolean reached = currentCount >= targetCount;
        Integer milestoneClaimed = reward != null ? reward.getMilestoneClaimed() : null;
        String claimStatus = reached ? (Integer.valueOf(1).equals(milestoneClaimed) ? "claimed" : "claimable") : "pending";
        return AppReferralIncomeVO.MilestoneProgressVO.builder()
            .currentCount(currentCount)
            .targetCount(targetCount)
            .progressPercent(progressPercent)
            .progressText(currentCount + "/" + targetCount)
            .reached(reached)
            .claimStatus(claimStatus)
            .claimStatusText(resolveClaimStatusText(claimStatus))
            .tipText("满 " + targetCount + " 台推荐可获得一次清全额贷款机会，达成后继续仅发放现金奖励")
            .build();
    }

    private AppReferralIncomeVO.CarRewardRuleVO buildCarRewardRule(RewardRule rule) {
        return AppReferralIncomeVO.CarRewardRuleVO.builder()
            .singleTotalCents(rule.singleTotalCents)
            .singleTotalText(formatCurrency(rule.singleTotalCents))
            .orderPayCents(rule.orderPayCents)
            .orderPayText(formatCurrency(rule.orderPayCents))
            .deliverySupplement(rule.deliverySupplement)
            .deliverySupplementText(formatCurrency(rule.deliverySupplement))
            .orderPayDelayHrs(rule.orderPayDelayHrs)
            .deliveryDelayDays(rule.deliveryDelayDays)
            .orderPayDesc("订单确认后 " + rule.orderPayDelayHrs + " 小时内到账")
            .deliveryDesc("实际提车后 " + rule.deliveryDelayDays + " 个工作日补发")
            .totalText(formatCurrency(rule.singleTotalCents))
            .build();
    }

    private AppReferralIncomeVO.StoreRewardRuleVO buildStoreRewardRule(DistReferralReward reward,
                                                                       List<DistReferralRecord> records,
                                                                       RewardRule rule) {
        int storeReferredCnt = firstNonNull(reward != null ? reward.getStoreReferredCnt() : null, countSignedStores(records));
        return AppReferralIncomeVO.StoreRewardRuleVO.builder()
            .storeReferralBonus(rule.storeReferralBonus)
            .storeReferralBonusText(formatCurrency(rule.storeReferralBonus))
            .storeReferredCnt(storeReferredCnt)
            .description("推荐一家门店成功加盟即可获得 " + formatCurrency(rule.storeReferralBonus) + "，签约后一次性结算，不限数量。")
            .build();
    }

    private List<AppReferralIncomeVO.ReferralRecordVO> buildReferralRecords(List<DistReferralRecord> records,
                                                                            RewardRule rule) {
        return records.stream()
            .map(record -> buildReferralRecord(record, rule))
            .collect(Collectors.toList());
    }

    /**
     * 把推荐购车和推荐门店两类记录统一成同一种卡片结构，并按记录所处阶段展示对应奖励文案。
     */
    private AppReferralIncomeVO.ReferralRecordVO buildReferralRecord(DistReferralRecord record, RewardRule rule) {
        String status = resolveRecordStatus(record);
        boolean storeRecord = REFERRAL_TYPE_STORE.equals(record.getReferralType());
        long orderBonus = valueOrDefault(record.getOrderBonusCents(), rule.orderPayCents);
        long deliveryBonus = valueOrDefault(record.getDeliveryBonusCents(), rule.deliverySupplement);
        long storeBonus = valueOrDefault(record.getTotalBonusCents(), rule.storeReferralBonus);
        String targetName = storeRecord ? record.getStoreName() : record.getCarModelName();
        // 门店推荐和购车推荐奖励结构不同，这里先分流，再映射成统一字段，前端就不用再做分支判断。
        return AppReferralIncomeVO.ReferralRecordVO.builder()
            .id(record.getId())
            .referralType(record.getReferralType())
            .referralTypeText(storeRecord ? "推荐门店" : "推荐购车")
            .refereeName(defaultDisplay(record.getRefereeName()))
            .targetName(defaultDisplay(targetName))
            .orderId(record.getOrderId())
            .orderNo(record.getOrderNo())
            .status(status)
            .statusText(resolveRecordStatusText(status))
            .orderBonusCents(storeRecord ? null : orderBonus)
            .orderBonusText(storeRecord ? "" : "下单 " + formatCurrency(orderBonus) + resolveBonusSuffix(record.getOrderBonusPaid(), status))
            .deliveryBonusCents(storeRecord ? null : deliveryBonus)
            .deliveryBonusText(storeRecord ? "" : "提车 " + formatCurrency(deliveryBonus) + resolveDeliverySuffix(record, status))
            .totalBonusCents(storeRecord ? storeBonus : valueOrDefault(record.getTotalBonusCents(), orderBonus + deliveryBonus))
            .totalBonusText(formatCurrency(storeRecord ? storeBonus : valueOrDefault(record.getTotalBonusCents(), orderBonus + deliveryBonus)))
            .storeBonusCents(storeRecord ? storeBonus : null)
            .storeBonusText(storeRecord ? "加盟 " + formatCurrency(storeBonus) + resolveBonusSuffix(record.getBonusPaid(), status) : "")
            .build();
    }

    private AppReferralIncomeVO.ShareActionVO buildShareAction(DistUser user) {
        String promotionCode = defaultString(user.getPromotionCode());
        return AppReferralIncomeVO.ShareActionVO.builder()
            .buttonText("分享推广码 · 继续推荐")
            .promotionCode(promotionCode)
            .shareTitle("使用我的推广码 " + promotionCode + " 了解购车福利")
            .build();
    }

    private List<DistReferralRecord> listReferralRecords(Long distUserId) {
        List<DistReferralRecord> records = distReferralRecordService.list(
            new LambdaQueryWrapper<DistReferralRecord>()
                .eq(DistReferralRecord::getReferrerId, distUserId)
                .orderByDesc(DistReferralRecord::getId)
                .last("limit 20")
        );
        return records != null ? records : Collections.emptyList();
    }

    private int countDeliveredCars(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_CAR.equals(record.getReferralType()))
            .filter(record -> "delivered".equals(record.getStatus())
                || "completed".equals(record.getStatus())
                || Integer.valueOf(1).equals(record.getDeliveryBonusPaid()))
            .count();
    }

    private int countSignedStores(List<DistReferralRecord> records) {
        return (int) records.stream()
            .filter(record -> REFERRAL_TYPE_STORE.equals(record.getReferralType()))
            .filter(record -> Integer.valueOf(1).equals(record.getStoreSigned()))
            .count();
    }

    /**
     * 把历史状态字段和奖励发放标记折算成一套前端可直接消费的推荐状态枚举。
     */
    private String resolveRecordStatus(DistReferralRecord record) {
        if (STATUS_CANCELLED.equals(record.getStatus())) {
            return STATUS_CANCELLED;
        }
        if (REFERRAL_TYPE_STORE.equals(record.getReferralType())) {
            return Integer.valueOf(1).equals(record.getStoreSigned()) ? "signed" : "pending_sign";
        }
        if ("delivered".equals(record.getStatus()) || "completed".equals(record.getStatus())
            || Integer.valueOf(1).equals(record.getDeliveryBonusPaid())) {
            return "delivered";
        }
        if (record.getOrderId() != null || "ordered".equals(record.getStatus())) {
            return "ordered";
        }
        return "pending_order";
    }

    private String resolveRecordStatusText(String status) {
        if ("delivered".equals(status)) {
            return "已提车";
        }
        if ("ordered".equals(status)) {
            return "待提车";
        }
        if ("pending_order".equals(status)) {
            return "待下单";
        }
        if ("signed".equals(status)) {
            return "已签约";
        }
        if ("pending_sign".equals(status)) {
            return "待签约";
        }
        if (STATUS_CANCELLED.equals(status)) {
            return "已取消";
        }
        return "进行中";
    }

    private String resolveDistributorStatusText(String status) {
        if ("effective".equals(status)) {
            return "有效";
        }
        if ("pending".equals(status)) {
            return "审核中";
        }
        if ("frozen".equals(status)) {
            return "冻结";
        }
        if ("expired".equals(status)) {
            return "已失效";
        }
        return "未激活";
    }

    private String resolveDistributorEffectiveText(String status) {
        if ("effective".equals(status)) {
            return "已激活";
        }
        if ("pending".equals(status)) {
            return "待审核";
        }
        return "未激活";
    }

    private String resolveClaimStatusText(String claimStatus) {
        if ("claimed".equals(claimStatus)) {
            return "已领取";
        }
        if ("claimable".equals(claimStatus)) {
            return "可领取";
        }
        return "达标后可领取";
    }

    private String resolveBonusSuffix(Integer paid, String status) {
        if (STATUS_CANCELLED.equals(status)) {
            return " 已取消";
        }
        return Integer.valueOf(1).equals(paid) ? " 已发放" : " 待发放";
    }

    private String resolveDeliverySuffix(DistReferralRecord record, String status) {
        if (STATUS_CANCELLED.equals(status)) {
            return " 已取消";
        }
        if ("delivered".equals(status)) {
            return " 已完成";
        }
        return Integer.valueOf(1).equals(record.getDeliveryBonusPaid()) ? " 已发放" : " 待发放";
    }

    private AppReferralManagerVO.ManagerCardVO buildManagerCard(DistUserRole currentRole,
                                                                String mgrStatus,
                                                                int mgrOrderCount,
                                                                int mgrTargetCount,
                                                                int contractSigned,
                                                                long managerBonusCents,
                                                                boolean qualified,
                                                                boolean effective) {
        int isMarketingMgr = currentRole != null && Boolean.TRUE.equals(currentRole.getIsMarketingMgr()) ? 1 : 0;
        return AppReferralManagerVO.ManagerCardVO.builder()
            .isMarketingMgr(isMarketingMgr)
            .mgrStatus(mgrStatus)
            .statusText(resolveManagerStatusText(mgrStatus, qualified, effective))
            .mgrOrderCount(mgrOrderCount)
            .mgrTargetCount(mgrTargetCount)
            .remainingOrderCount(Math.max(mgrTargetCount - mgrOrderCount, 0))
            .contractSigned(contractSigned)
            .managerBonusCents(managerBonusCents)
            .managerBonusText(formatYuanPlain(managerBonusCents) + " 元/人")
            .qualified(qualified)
            .effective(effective)
            .build();
    }

    private AppReferralManagerVO.PromotionProgressVO buildPromotionProgress(boolean qualified, int contractSigned, boolean effective) {
        boolean step2Signed = contractSigned == 1;
        return AppReferralManagerVO.PromotionProgressVO.builder()
            .step1Reached(qualified)
            .step2Signed(step2Signed)
            .step3Effective(effective)
            .currentStep(resolveCurrentStep(qualified, step2Signed, effective))
            .build();
    }

    private AppReferralManagerVO.TeamOverviewVO buildTeamOverview(DistReferralReward reward,
                                                                  long managerBonusCents,
                                                                  long monthlyManagerBonusCents,
                                                                  TeamContext teamContext) {
        return AppReferralManagerVO.TeamOverviewVO.builder()
            .monthlyManagerBonusCents(monthlyManagerBonusCents)
            .monthlyManagerBonusText(formatYuanPlain(monthlyManagerBonusCents))
            .teamTotalCount(resolveTeamTotalCount(reward, teamContext))
            .directTeamCount(resolveDirectTeamCount(reward, teamContext.directMembers))
            .teamRewardRuleCents(managerBonusCents)
            .teamRewardRuleText(formatYuanPlain(managerBonusCents) + " 元/人")
            .build();
    }

    /**
     * 计算直属成员的分支奖励预估，同时遵守“平级经理截流”规则，遇到已生效经理分支就停止累计。
     */
    private List<AppReferralManagerVO.TeamMemberVO> buildTeamMemberList(TeamContext teamContext, long managerBonusCents) {
        if (teamContext.directMembers.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Integer> descendantCountCache = new HashMap<>();
        Map<Long, Integer> branchRewardCountCache = new HashMap<>();
        List<AppReferralManagerVO.TeamMemberVO> list = new ArrayList<>();
        for (DistUser member : teamContext.directMembers) {
            DistUserRole memberRole = teamContext.roleMap.get(member.getId());
            boolean selfPeerManagerStop = isEffectiveManager(memberRole);
            // 直属成员自己一旦已经是生效经理，这条分支就不能继续给上级累计团队奖励。
            int subTeamCount = countDescendants(member.getId(), teamContext.childrenMap, descendantCountCache);
            int branchRewardCount = selfPeerManagerStop ? 0
                : countEligibleBranchMembers(member.getId(), teamContext.childrenMap, teamContext.roleMap, branchRewardCountCache);
            long branchRewardCents = branchRewardCount * managerBonusCents;

            list.add(AppReferralManagerVO.TeamMemberVO.builder()
                .userId(member.getId())
                .username(defaultDisplay(member.getUsername()))
                .avatar(member.getAvatar())
                .roleType(member.getRoleType() != null ? member.getRoleType().getCode() : "")
                .roleText(resolveRoleText(member.getRoleType() != null ? member.getRoleType().getCode() : ""))
                .mgrOrderCount(memberRole != null && memberRole.getMgrOrderCount() != null ? memberRole.getMgrOrderCount() : 0)
                .subTeamCount(subTeamCount)
                .branchRewardCents(branchRewardCents)
                .branchRewardText(selfPeerManagerStop ? "" : formatSignedYuanPlain(branchRewardCents))
                .peerManagerStop(selfPeerManagerStop)
                .peerManagerStopText(selfPeerManagerStop ? "平级=截止" : "")
                .build());
        }

        list.sort(Comparator
            .comparing(AppReferralManagerVO.TeamMemberVO::getBranchRewardCents, Comparator.nullsFirst(Comparator.reverseOrder()))
            .thenComparing(AppReferralManagerVO.TeamMemberVO::getUserId, Comparator.nullsLast(Comparator.naturalOrder())));
        return list;
    }

    private AppReferralManagerVO.PrimaryActionVO buildPrimaryAction(boolean effective) {
        return AppReferralManagerVO.PrimaryActionVO.builder()
            .code(ACTION_CODE_CONTACT_STORE_SIGN)
            .text(effective ? "查看团队" : "联系门店·申请签约")
            .enabled(!effective)
            .build();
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

        // 团队树表是额外的统计来源，存在时优先复用，避免重新推导总人数等指标。
        List<DistReferralTeamTree> teamTreeList = distReferralTeamTreeService.list(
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
        if (reward != null && reward.getAllTeamCnt() != null) {
            return reward.getAllTeamCnt();
        }
        if (!teamContext.teamTreeList.isEmpty()) {
            return teamContext.teamTreeList.size();
        }
        return teamContext.userMap.size();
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
    private long calculateMonthlyManagerBonus(Long distUserId) {
        List<DistReferralIncomeDetail> details = distReferralIncomeDetailService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>()
                .eq(DistReferralIncomeDetail::getUserId, distUserId)
                .eq(DistReferralIncomeDetail::getIncomeType, MANAGER_BONUS_TYPE)
                .in(DistReferralIncomeDetail::getIncomeStatus, INCOME_STATUS_AVAILABLE, INCOME_STATUS_SETTLED)
        );
        if (details == null || details.isEmpty()) {
            return 0L;
        }

        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        LocalDateTime nextMonthStart = monthStart.plusMonths(1);
        long total = 0L;
        for (DistReferralIncomeDetail detail : details) {
            // 同一类奖励在不同状态下生效时间不同，所以要交给统一方法按状态挑时间字段。
            if (isInCurrentMonth(detail, monthStart, nextMonthStart)) {
                total += valueOrDefault(detail.getAmountCents(), 0L);
            }
        }
        return total;
    }

    private boolean isInCurrentMonth(DistReferralIncomeDetail detail, LocalDateTime monthStart, LocalDateTime nextMonthStart) {
        if (INCOME_STATUS_AVAILABLE.equals(detail.getIncomeStatus()) && isBetween(detail.getAvailableTime(), monthStart, nextMonthStart)) {
            return true;
        }
        if (INCOME_STATUS_SETTLED.equals(detail.getIncomeStatus()) && isBetween(detail.getSettledTime(), monthStart, nextMonthStart)) {
            return true;
        }
        return isBetween(toLocalDateTime(detail.getCreateTime()), monthStart, nextMonthStart);
    }

    private boolean isBetween(LocalDateTime value, LocalDateTime start, LocalDateTime end) {
        return value != null && !value.isBefore(start) && value.isBefore(end);
    }

    private LocalDateTime toLocalDateTime(Date value) {
        if (value == null) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(value.getTime()), ZoneId.systemDefault());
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
     * 递归统计某条分支内还能贡献团队奖励的人数，一旦遇到生效经理就立即截断该分支。
     */
    private int countEligibleBranchMembers(Long userId,
                                           Map<Long, List<DistUser>> childrenMap,
                                           Map<Long, DistUserRole> roleMap,
                                           Map<Long, Integer> cache) {
        Integer cached = cache.get(userId);
        if (cached != null) {
            return cached;
        }
        // 命中平级经理截流点后，这个节点及其后代都不再归当前上级计奖。
        if (isEffectiveManager(roleMap.get(userId))) {
            cache.put(userId, 0);
            return 0;
        }

        int count = 1;
        for (DistUser child : childrenMap.getOrDefault(userId, Collections.emptyList())) {
            count += countEligibleBranchMembers(child.getId(), childrenMap, roleMap, cache);
        }
        cache.put(userId, count);
        return count;
    }

    /**
     * 兼容多种历史字段，只要任一标记表明经理已生效，就视为当前成员已经完成经理生效。
     */
    private boolean isEffectiveManager(DistUserRole role) {
        return role != null
            && ((Boolean.TRUE.equals(role.getIsMarketingMgr()) && MANAGER_STATUS_EFFECTIVE.equals(role.getMgrStatus()))
            || Boolean.TRUE.equals(role.getContractSigned())
            || role.getMgrEffectiveAt() != null);
    }

    private String resolveManagerStatusText(String mgrStatus, boolean qualified, boolean effective) {
        if (effective) {
            return "已生效";
        }
        if (qualified || MANAGER_STATUS_APPROVED.equals(mgrStatus)) {
            return "已达标";
        }
        if (MANAGER_STATUS_APPLIED.equals(mgrStatus)) {
            return "申请中";
        }
        return "未开始";
    }

    private String resolveCurrentStep(boolean qualified, boolean step2Signed, boolean effective) {
        if (effective) {
            return "completed";
        }
        if (step2Signed) {
            return "step3";
        }
        if (qualified) {
            return "step2";
        }
        return "step1";
    }

    private String resolveRoleText(String roleType) {
        if ("owner".equals(roleType)) {
            return "车主客户";
        }
        if ("salesman".equals(roleType)) {
            return "推广顾问";
        }
        if ("store".equals(roleType)) {
            return "门店伙伴";
        }
        if ("district_agent".equals(roleType)) {
            return "区代";
        }
        if ("city_agent".equals(roleType)) {
            return "市代";
        }
        if ("province_agent".equals(roleType)) {
            return "省代";
        }
        if ("admin".equals(roleType)) {
            return "总部";
        }
        return "普通用户";
    }

    private long valueOrDefault(Long value, long defaultValue) {
        return value != null ? value : defaultValue;
    }

    private int firstNonNull(Integer value, int defaultValue) {
        return value != null ? value : defaultValue;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String defaultString(String value) {
        return value != null ? value : "";
    }

    private String defaultDisplay(String value) {
        return hasText(value) ? value : "--";
    }

    private String formatCurrency(long cents) {
        BigDecimal yuan = BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        DecimalFormat format = new DecimalFormat("#,##0.##");
        return "¥" + format.format(yuan);
    }

    private String formatYuanPlain(long cents) {
        BigDecimal yuan = BigDecimal.valueOf(cents)
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros();
        return new DecimalFormat("#,##0.##").format(yuan);
    }

    private String formatSignedYuanPlain(long cents) {
        return "+" + formatYuanPlain(cents);
    }

    /**
     * 奖励规则快照：当奖励表未写入覆盖值时，自动回退到系统默认规则。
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
}
