package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistFreeCarRedemption;
import com.ruoyi.server.entity.domain.DistFreeCarRedemptionLog;
import com.ruoyi.server.entity.domain.DistFinanceLedger;
import com.ruoyi.server.entity.domain.DistOwnerReferralEntitlement;
import com.ruoyi.server.entity.domain.DistOwnerReferralProgram;
import com.ruoyi.server.entity.domain.DistReferralIncomeDetail;
import com.ruoyi.server.entity.domain.DistReferralRecord;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.entity.dto.AppFreeCarApplyDTO;
import com.ruoyi.server.entity.dto.AppReferralRewardModeDTO;
import com.ruoyi.server.entity.dto.StoreFreeCarReviewDTO;
import com.ruoyi.server.entity.vo.AppFreeCarCodeVO;
import com.ruoyi.server.entity.vo.AppFreeCarStoreVO;
import com.ruoyi.server.entity.vo.AppReferralIncomeVO;
import com.ruoyi.server.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.server.entity.vo.StoreFreeCarRedemptionVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.enums.PaymentType;
import com.ruoyi.server.enums.UserRoleDistributorStatus;
import com.ruoyi.server.mapper.DistFreeCarRedemptionMapper;
import com.ruoyi.server.mapper.DistFreeCarRedemptionLogMapper;
import com.ruoyi.server.mapper.DistFinanceLedgerMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistOwnerReferralEntitlementMapper;
import com.ruoyi.server.mapper.DistOwnerReferralProgramMapper;
import com.ruoyi.server.mapper.DistReferralRecordMapper;
import com.ruoyi.server.utils.DistUserIdentitySupport;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.ruoyi.system.service.ISysConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** 车主转介绍 V3 方案、逐单权益和免费车兑换状态机。 */
@Service
@Lazy
@RequiredArgsConstructor
public class OwnerReferralProgramService {
    public static final String RULE_VERSION = "owner_referral_v3";
    public static final String MODE_UNSELECTED = "UNSELECTED";
    public static final String MODE_CASH = "CASH";
    public static final String MODE_FREE_CAR = "FREE_CAR";
    public static final String MODE_LOAN_OFFSET = "LOAN_OFFSET";
    public static final String FREE_CAR_EXCLUSION = "FREE_CAR_REDEMPTION";
    public static final String REDEMPTION_PENDING_STORE_REVIEW = "pending_store_review";
    public static final String REDEMPTION_STORE_APPROVED = "store_approved";
    public static final String REDEMPTION_STORE_REJECTED = "store_rejected";
    public static final String REDEMPTION_CODE_ISSUED = "code_issued";
    public static final String REDEMPTION_QUALIFIED = "qualified";
    public static final String REDEMPTION_ORDER_LOCKED = "order_locked";
    public static final String REDEMPTION_CONSUMED = "consumed";
    private static final String CUTOVER_KEY = "dist.referral.owner.v3.cutover";
    private static final LocalDateTime DEFAULT_CUTOVER = LocalDateTime.of(2026, 8, 21, 0, 0);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final DistOwnerReferralProgramMapper programMapper;
    private final DistOwnerReferralEntitlementMapper entitlementMapper;
    private final DistFreeCarRedemptionMapper redemptionMapper;
    private final DistFreeCarRedemptionLogMapper redemptionLogMapper;
    private final DistFinanceLedgerMapper financeLedgerMapper;
    private final DistOrderMapper orderMapper;
    private final DistReferralRecordMapper referralRecordMapper;
    private final IDistReferralRecordService referralRecordService;
    private final IDistReferralIncomeDetailService incomeService;
    private final IDistUserRoleService userRoleService;
    private final IDistUserService userService;
    private final IDistStoreService storeService;
    private final IDeliveryRuleConfigService ruleConfigService;
    private final IDistLoanReferralBenefitService loanBenefitService;
    private final IDistBusinessAttributionSnapshotService attributionSnapshotService;
    private final OwnerReferralWithdrawalService withdrawalService;
    private final FinanceComplianceService financeComplianceService;
    private final ISysConfigService sysConfigService;
    private final DistMessageNotifyService messageNotifyService;

    public boolean isV3(CarOrder order) {
        return order != null && order.getDepositPaidTime() != null
            && !order.getDepositPaidTime().isBefore(cutoverTime());
    }

    /** 定金到账时快照模式和金额；未选择模式也不阻塞被推荐人的订单。 */
    @Transactional(rollbackFor = Exception.class)
    public String onReferralDeposit(CarOrder order, DistReferralRecord record) {
        if (!isV3(order) || record == null || record.getReferrerId() == null) return null;
        DistUser beneficiary = userService.getById(record.getReferrerId());
        if (!DistUserIdentitySupport.hasOwnerIdentity(beneficiary)) return null;
        DistOwnerReferralProgram program = ensureProgram(record.getReferrerId());
        if (program == null) return null;
        if (!"active".equals(program.getProgramStatus())) return MODE_UNSELECTED;
        program = reconcileActiveLoan(program);
        DistOwnerReferralEntitlement existing = findEntitlement(order.getId(), false);
        if (existing != null) return existing.getRewardMode();

        String mode = loanBenefitService.hasActiveLoanForRewards(record.getReferrerId())
            ? MODE_LOAN_OFFSET : program.getRewardMode();
        DistOwnerReferralEntitlement entitlement = new DistOwnerReferralEntitlement();
        entitlement.setProgramId(program.getId());
        entitlement.setBeneficiaryUserId(record.getReferrerId());
        entitlement.setReferralRecordId(record.getId());
        entitlement.setSourceOrderId(order.getId());
        entitlement.setQualificationOrderId(program.getQualificationOrderId());
        entitlement.setRewardMode(mode);
        entitlement.setEntitlementStatus(statusAtDeposit(mode));
        entitlement.setOrderRewardCents(program.getOrderRewardCents());
        entitlement.setDeliveryRewardCents(program.getDeliveryRewardCents());
        entitlement.setMilestoneCounted(0);
        entitlement.setDepositPaidTime(order.getDepositPaidTime());
        entitlement.setIdempotencyKey("OWNER_REFERRAL_V3:" + order.getId());
        entitlement.setRuleSnapshot(snapshot(program, mode));
        entitlement.setCreateBy("referral-v3-event");
        entitlement.setCreateTime(new Date());
        try {
            entitlementMapper.insert(entitlement);
        } catch (DuplicateKeyException duplicate) {
            DistOwnerReferralEntitlement concurrent = findEntitlement(order.getId(), false);
            if (concurrent != null) return concurrent.getRewardMode();
            throw duplicate;
        }
        syncRecordAtDeposit(record, program, mode);
        if (MODE_CASH.equals(mode)) createDepositIncome(entitlement, record, order);
        return mode;
    }

    /** 只有合同、尾款、交付三个事实齐备，现金才解冻或免费车进度才加一。 */
    @Transactional(rollbackFor = Exception.class)
    public String onReferralDelivered(CarOrder order, DistReferralRecord record) {
        if (order == null || record == null) return null;
        DistOwnerReferralEntitlement entitlement = findEntitlement(order.getId(), true);
        if (entitlement == null) return null;
        if (order.getContractSignedTime() == null || order.getFinalPaymentPaidTime() == null
            || order.getDeliveredTime() == null) return entitlement.getRewardMode();
        entitlement.setDeliveredTime(order.getDeliveredTime());
        if (MODE_UNSELECTED.equals(entitlement.getRewardMode())) {
            entitlement.setEntitlementStatus("waiting_mode_delivered");
        } else if (MODE_CASH.equals(entitlement.getRewardMode())) {
            settleCashEntitlement(entitlement, record, order);
            entitlement.setEntitlementStatus("cash_pending_finance");
        } else if (MODE_FREE_CAR.equals(entitlement.getRewardMode())) {
            entitlement.setEntitlementStatus("free_car_counted");
            entitlement.setMilestoneCounted(1);
            syncCompletedRecord(record, false);
        } else if (MODE_LOAN_OFFSET.equals(entitlement.getRewardMode())) {
            // 贷款模式不产生现金流水，但交车事实必须落到权益快照，后续金融审核
            // 才能按这一单绑定月供或结清任务，并保证事件重放不会重复计数。
            entitlement.setEntitlementStatus("loan_imported");
            entitlement.setMilestoneCounted(1);
            syncCompletedRecord(record, false);
        }
        entitlementMapper.updateById(entitlement);
        return entitlement.getRewardMode();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppReferralIncomeVO.ProgramVO selectMode(Long userId, AppReferralRewardModeDTO dto) {
        DistOwnerReferralProgram program = lockProgram(userId);
        if (program == null) throw new ServiceException("请先支付有效购车定金获得推广资格");
        if (!"active".equals(program.getProgramStatus())) throw new ServiceException("当前推广资格已冻结");
        if (!Objects.equals(program.getRevision(), dto.getExpectedRevision())) {
            throw new ServiceException("收益方案已变化，请刷新后重试");
        }
        program = reconcileActiveLoan(program);
        if (loanBenefitService.hasActiveLoanForRewards(userId)) {
            throw new ServiceException("当前存在有效贷款，转介绍收益将优先抵扣月供");
        }
        String requested = dto.getMode().trim().toUpperCase(Locale.ROOT);
        if (!List.of(MODE_CASH, MODE_FREE_CAR).contains(requested)) {
            throw new ServiceException("不支持的收益模式");
        }
        String current = program.getRewardMode();
        // 奖励金只能作为首次选择，或免费车方案的单向转换目标；现金方案不能再切回免费车。
        if (Objects.equals(current, requested)) {
            return buildProgramVO(program);
        }
        if (MODE_CASH.equals(current) && MODE_FREE_CAR.equals(requested)) {
            throw new ServiceException("奖励金方案不能改为免费全款车");
        }
        if (MODE_FREE_CAR.equals(current) && MODE_CASH.equals(requested)) {
            if (freeCarProgress(program.getId()) >= program.getTargetCount()) {
                throw new ServiceException("已达到10台免费车目标，不能再改为奖励金");
            }
            if (redemptionMapper.selectCount(new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getProgramId, program.getId())) > 0) {
                throw new ServiceException("已提交免费车兑换申请，不能再转为奖励金");
            }
            program.setFreeCarAbandoned(1);
        }
        if (MODE_FREE_CAR.equals(requested)
            && (Integer.valueOf(1).equals(program.getFreeCarUsed())
                || Integer.valueOf(1).equals(program.getFreeCarAbandoned()))) {
            throw new ServiceException("免费全款车机会已使用或已放弃");
        }
        program.setRewardMode(requested);
        program.setRevision(program.getRevision() + 1);
        program.setUpdateBy("owner-referral-app");
        programMapper.updateById(program);
        if (MODE_FREE_CAR.equals(current) && MODE_CASH.equals(requested)) {
            convertFreeCarEntitlementsToCash(program);
        } else {
            classifyWaitingEntitlements(program, requested);
        }
        return buildProgramVO(program);
    }

    @Transactional(rollbackFor = Exception.class)
    public void onReferralInvalidated(Long orderId) {
        DistOwnerReferralEntitlement entitlement = findEntitlement(orderId, true);
        if (entitlement == null || "void".equals(entitlement.getEntitlementStatus())) return;
        entitlement.setEntitlementStatus("void");
        entitlement.setMilestoneCounted(0);
        entitlement.setUpdateBy("referral-refund-event");
        entitlementMapper.updateById(entitlement);
    }

    /** 在旧收益 VO 上追加 V3 状态，旧客户端忽略新增字段即可继续工作。 */
    @Transactional(rollbackFor = Exception.class)
    public void enrichIncome(Long userId, AppReferralIncomeVO income) {
        DistOwnerReferralProgram program = ensureProgram(userId);
        if (program != null) program = reconcileActiveLoan(program);
        income.setProgram(program == null ? AppReferralIncomeVO.ProgramVO.builder()
            .eligible(false).availableModes(List.of()).build() : buildProgramVO(program));
        income.setWallet(withdrawalService.wallet(userId));
        income.setRedemption(buildRedemptionVO(program));
        DistUser user = userService.getById(userId);
        DistUserRole role = userRoleService.getById(userId);
        List<String> tabs = new ArrayList<>(List.of("personal"));
        if (user != null && (user.getRoleType() == DistUserRoleType.OWNER
            || user.getRoleType() == DistUserRoleType.SALESMAN)
            && role != null && role.getMgrStatus() != null) tabs.add("team");
        income.setTabs(tabs);
        if (program != null && !loanBenefitService.hasActiveLoanForRewards(userId)) {
            int current = freeCarProgress(program.getId());
            income.setMilestoneProgress(AppReferralIncomeVO.MilestoneProgressVO.builder()
                .currentCount(current).targetCount(program.getTargetCount())
                .pendingCount(freeCarPendingCount(program.getId()))
                .claimStatus(Integer.valueOf(1).equals(program.getFreeCarUsed()) ? "claimed"
                    : current >= program.getTargetCount() ? "claimable" : "pending")
                .milestoneType(MODE_FREE_CAR.equals(program.getRewardMode()) ? "free_car" : "cash_only")
                .carPriceLimitCents(program.getFreeCarPriceLimitCents())
                .usedOnce(Integer.valueOf(1).equals(program.getFreeCarUsed()))
                .postMilestoneMode("cash_only").build());
            income.setRewardMode(program.getRewardMode());
        }
    }

    public List<AppFreeCarStoreVO> listSelectableStores() {
        return storeService.list(new LambdaQueryWrapper<DistStore>()
            .eq(DistStore::getStatus, "0")
            .eq(DistStore::getContractStatus, "signed")
            .orderByAsc(DistStore::getProvinceName).orderByAsc(DistStore::getCityName)
            .orderByAsc(DistStore::getStoreName)).stream().map(store -> {
                DistUser manager = store.getUserId() == null ? null : userService.getById(store.getUserId());
                return AppFreeCarStoreVO.builder()
                    .storeId(store.getId()).storeName(store.getStoreName())
                    .provinceName(store.getProvinceName()).cityName(store.getCityName())
                    .districtName(store.getDistrictName()).address(store.getLocation())
                    .phone(manager == null ? null : manager.getPhone())
                    .available(true).build();
            }).toList();
    }

    /** 门店端仅查询当前门店的免费车兑换申请，避免把其他门店的车主资料下发。 */
    @Transactional(readOnly = true)
    public Page<StoreFreeCarRedemptionVO> listForStore(Long storeUserId, Integer pageNum,
                                                       Integer pageSize, String status) {
        DistUser storeUser = requireStoreUser(storeUserId);
        Page<DistFreeCarRedemption> source = redemptionMapper.selectPage(
            new Page<>(pageNum == null || pageNum < 1 ? 1 : pageNum,
                pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100)),
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getSelectedStoreId, storeUser.getStoreId())
                .eq(status != null && !status.isBlank(), DistFreeCarRedemption::getRedemptionStatus,
                    status == null ? null : status.trim())
                .orderByDesc(DistFreeCarRedemption::getCreateTime));
        return toStoreRedemptionPage(source);
    }

    /**
     * 查询已发生核验的兑换单。以 verifiedTime 为准，而非当前状态，确保交付、上牌后仍可追溯门店核销事实。
     */
    @Transactional(readOnly = true)
    public Page<StoreFreeCarRedemptionVO> listVerificationRecordsForStore(Long storeUserId,
                                                                           Integer pageNum, Integer pageSize) {
        DistUser storeUser = requireStoreUser(storeUserId);
        Page<DistFreeCarRedemption> source = redemptionMapper.selectPage(
            new Page<>(pageNum == null || pageNum < 1 ? 1 : pageNum,
                pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100)),
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getSelectedStoreId, storeUser.getStoreId())
                .isNotNull(DistFreeCarRedemption::getVerifiedTime)
                // 同一秒内多条核验记录按主键稳定排序，避免分页追加时出现重复或漏项。
                .orderByDesc(DistFreeCarRedemption::getVerifiedTime)
                .orderByDesc(DistFreeCarRedemption::getId));
        return toStoreRedemptionPage(source);
    }

    private DistUser requireStoreUser(Long storeUserId) {
        DistUser storeUser = userService.getById(storeUserId);
        if (storeUser == null || storeUser.getRoleType() != DistUserRoleType.STORE
            || storeUser.getStoreId() == null) {
            throw new ServiceException("当前账号不是门店管理员");
        }
        return storeUser;
    }

    private Page<StoreFreeCarRedemptionVO> toStoreRedemptionPage(Page<DistFreeCarRedemption> source) {
        Page<StoreFreeCarRedemptionVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(this::toStoreRedemptionVO).toList());
        return result;
    }

    /** 申请人主动填写的联系电话用于门店电话回访；动态码仍不会进入列表接口。 */
    private StoreFreeCarRedemptionVO toStoreRedemptionVO(DistFreeCarRedemption item) {
        String itemStatus = item.getRedemptionStatus();
        return StoreFreeCarRedemptionVO.builder()
            .id(item.getId()).applicationNo(item.getApplicationNo())
            .applicantName(item.getApplicantName()).applicantPhone(item.getApplicantPhone())
            .status(itemStatus).statusText(redemptionStatusText(itemStatus))
            .reviewRemark(item.getStoreReviewRemark()).subsidyCapCents(item.getPriceLimitCents())
            .orderId(item.getGiftOrderId()).createTime(toLocalDateTime(item.getCreateTime()))
            .auditTime(item.getStoreReviewTime()).verifiedTime(item.getVerifiedTime())
            .qualifiedTime(item.getQualifiedTime()).deliveredTime(item.getDeliveredTime())
            .canReview(REDEMPTION_PENDING_STORE_REVIEW.equals(itemStatus))
            .canVerify(REDEMPTION_CODE_ISSUED.equals(itemStatus)).build();
    }

    private LocalDateTime toLocalDateTime(Date value) {
        return value == null ? null : value.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    private String redemptionStatusText(String status) {
        return switch (String.valueOf(status)) {
            case REDEMPTION_PENDING_STORE_REVIEW -> "待门店审核";
            case REDEMPTION_STORE_APPROVED -> "门店审核通过";
            case REDEMPTION_STORE_REJECTED -> "门店已退回";
            case REDEMPTION_CODE_ISSUED -> "待门店核销";
            case REDEMPTION_QUALIFIED -> "购车资格已生效";
            case REDEMPTION_ORDER_LOCKED -> "已下单，待签合同";
            case REDEMPTION_CONSUMED -> "资格已使用";
            default -> "状态异常";
        };
    }

    @Transactional(rollbackFor = Exception.class)
    public AppReferralIncomeVO.RedemptionVO applyRedemption(Long userId, AppFreeCarApplyDTO dto) {
        DistOwnerReferralProgram program = lockProgram(userId);
        if (program == null || !MODE_FREE_CAR.equals(program.getRewardMode())) {
            throw new ServiceException("当前不是免费全款车模式");
        }
        if (!"active".equals(program.getProgramStatus())) throw new ServiceException("当前推广资格已冻结");
        if (!Objects.equals(program.getRevision(), dto.getExpectedRevision())) {
            throw new ServiceException("兑换进度已变化，请刷新后重试");
        }
        if (Integer.valueOf(1).equals(program.getFreeCarUsed())) throw new ServiceException("免费车机会已使用");
        int targetCount = program.getTargetCount() == null ? 10 : Math.max(program.getTargetCount(), 1);
        if (freeCarProgress(program.getId()) < targetCount) throw new ServiceException("尚未达到免费车兑换进度");
        DistStore store = storeService.getById(dto.getStoreId());
        if (store == null || !"0".equals(store.getStatus()) || !"signed".equals(store.getContractStatus())) {
            throw new ServiceException("所选门店当前不可交付，请重新选择");
        }
        String applicantName = normalizeApplicantName(dto.getApplicantName());
        String applicantPhone = normalizeApplicantPhone(dto.getApplicantPhone());
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getProgramId, program.getId()).last("FOR UPDATE"), false);
        String beforeStatus = redemption == null ? null : redemption.getRedemptionStatus();
        if (redemption != null && !REDEMPTION_STORE_REJECTED.equals(beforeStatus)) {
            throw new ServiceException("已有免费车申请正在处理中或资格已经生效");
        }
        if (redemption == null) {
            redemption = new DistFreeCarRedemption();
            redemption.setApplicationNo("FCR" + IdUtils.fastSimpleUUID().substring(0, 18).toUpperCase());
            redemption.setProgramId(program.getId());
            redemption.setApplicantUserId(userId);
            redemption.setQualificationOrderId(program.getQualificationOrderId());
            redemption.setRevision(0);
            redemption.setCreateBy("owner-referral-app");
        }
        redemption.setSelectedStoreId(store.getId());
        redemption.setSelectedStoreName(store.getStoreName());
        redemption.setTargetCountSnapshot(targetCount);
        // 补贴额度必须在门店核销成功的瞬间冻结，申请阶段不提前快照。
        redemption.setPriceLimitCents(null);
        redemption.setApplicantName(applicantName);
        redemption.setApplicantPhone(applicantPhone);
        redemption.setStoreReviewByUserId(null);
        redemption.setStoreReviewTime(null);
        redemption.setStoreReviewRemark(null);
        redemption.setAuditRemark(null);
        redemption.setCodeHash(null);
        redemption.setCodeExpireTime(null);
        redemption.setRedemptionStatus(REDEMPTION_PENDING_STORE_REVIEW);
        int redemptionRevision = redemption.getRevision() == null ? 0 : redemption.getRevision();
        redemption.setRevision(redemptionRevision == Integer.MAX_VALUE ? Integer.MAX_VALUE : redemptionRevision + 1);
        if (redemption.getId() == null) redemptionMapper.insert(redemption);
        else redemptionMapper.updateById(redemption);
        appendRedemptionLog(redemption.getId(), "APPLY", beforeStatus, REDEMPTION_PENDING_STORE_REVIEW, userId,
            "owner-app", "用户选择门店 " + store.getStoreName() + "，申请人 " + applicantName);
        program.setRevision(program.getRevision() + 1);
        programMapper.updateById(program);
        return toRedemptionVO(redemption, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public AppFreeCarCodeVO issueCode(Long userId, Long redemptionId) {
        DistOwnerReferralProgram program = findProgram(userId, false);
        if (program == null || !MODE_FREE_CAR.equals(program.getRewardMode())) {
            throw new ServiceException("当前没有可用的免费车兑换方案");
        }
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(new LambdaQueryWrapper<DistFreeCarRedemption>()
            .eq(DistFreeCarRedemption::getId, redemptionId)
            .eq(DistFreeCarRedemption::getProgramId, program.getId())
            .eq(DistFreeCarRedemption::getApplicantUserId, userId).last("FOR UPDATE"), false);
        if (redemption == null || !List.of(REDEMPTION_STORE_APPROVED, REDEMPTION_CODE_ISSUED)
            .contains(redemption.getRedemptionStatus())) {
            throw new ServiceException("兑换申请尚未审核通过");
        }
        String beforeStatus = redemption.getRedemptionStatus();
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        LocalDateTime expire = LocalDateTime.now().plusMinutes(5);
        redemption.setCodeHash(hash(redemption.getId() + ":" + code));
        redemption.setCodeExpireTime(expire);
        redemption.setRedemptionStatus(REDEMPTION_CODE_ISSUED);
        redemption.setRevision(redemption.getRevision() == null ? 1 : redemption.getRevision() + 1);
        redemptionMapper.updateById(redemption);
        appendRedemptionLog(redemption.getId(), "ISSUE_CODE", beforeStatus, REDEMPTION_CODE_ISSUED, userId,
            "owner-app", "动态码有效至 " + expire);
        return AppFreeCarCodeVO.builder().redemptionId(redemption.getId())
            .applicationNo(redemption.getApplicationNo()).code(code).expireTime(expire)
            .storeId(redemption.getSelectedStoreId()).storeName(redemption.getSelectedStoreName()).build();
    }

    @Transactional(rollbackFor = Exception.class)
    public AppReferralIncomeVO.RedemptionVO verifyForStore(Long storeUserId, Long redemptionId, String code) {
        DistFreeCarRedemption redemption = requireValidCodeForStore(storeUserId, code, redemptionId);
        assertRedemptionStillEligible(redemption);
        String beforeStatus = redemption.getRedemptionStatus();
        Long subsidyCap = ruleConfigService.getConfig().getFreeCarPriceLimitCents();
        if (subsidyCap == null || subsidyCap <= 0L) throw new ServiceException("免费车补贴上限配置无效");
        LocalDateTime now = LocalDateTime.now();
        redemption.setRedemptionStatus(REDEMPTION_QUALIFIED);
        redemption.setVerifiedByUserId(storeUserId);
        redemption.setVerifiedTime(now);
        redemption.setQualifiedTime(now);
        redemption.setPriceLimitCents(subsidyCap);
        redemption.setCodeHash(null);
        redemption.setCodeExpireTime(null);
        redemption.setRevision(redemption.getRevision() == null ? 1 : redemption.getRevision() + 1);
        redemptionMapper.updateById(redemption);
        appendRedemptionLog(redemption.getId(), "VERIFY_CODE", beforeStatus,
            REDEMPTION_QUALIFIED, storeUserId, "store-app", "门店核销通过，补贴上限=" + subsidyCap + "分");
        String capText = String.format(Locale.CHINA, "%,.2f", subsidyCap / 100.0D);
        // 通知服务会在当前事务提交后再落站内信，并以场景、接收人、业务键保证幂等。
        messageNotifyService.publishPersonalInAppNotification("free_car_qualified",
            redemption.getApplicantUserId(), "FREE_CAR_QUALIFIED:" + redemption.getId(),
            "免费车购车资格已生效", "您已获得免费全款车资格，本次最高补贴 ¥" + capText
                + "。超额差价、套餐、保险、购置税、上牌服务费等由您承担，请前往选车下单。");
        return toRedemptionVO(redemption, true);
    }

    /** 门店先电话确认申请信息，再决定是否允许用户生成现场动态码。 */
    @Transactional(rollbackFor = Exception.class)
    public AppReferralIncomeVO.RedemptionVO reviewForStore(Long storeUserId, Long redemptionId,
                                                            StoreFreeCarReviewDTO dto) {
        DistUser storeUser = requireStoreUser(storeUserId);
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getId, redemptionId)
                .eq(DistFreeCarRedemption::getSelectedStoreId, storeUser.getStoreId())
                .last("FOR UPDATE"), false);
        if (redemption == null || !REDEMPTION_PENDING_STORE_REVIEW.equals(redemption.getRedemptionStatus())) {
            throw new ServiceException("兑换申请不存在、不属于当前门店或已处理");
        }
        String action = dto.getAction().trim().toLowerCase(Locale.ROOT);
        String remark = dto.getRemark() == null ? null : dto.getRemark().trim();
        String targetStatus;
        if ("approve".equals(action)) {
            assertRedemptionStillEligible(redemption);
            targetStatus = REDEMPTION_STORE_APPROVED;
        } else if ("reject".equals(action)) {
            if (remark == null || remark.isBlank()) throw new ServiceException("退回原因不能为空");
            targetStatus = REDEMPTION_STORE_REJECTED;
        } else {
            throw new ServiceException("审核动作只支持 approve 或 reject");
        }
        redemption.setRedemptionStatus(targetStatus);
        redemption.setStoreReviewByUserId(storeUserId);
        redemption.setStoreReviewTime(LocalDateTime.now());
        redemption.setStoreReviewRemark(remark);
        // 兼容现有查询字段，但审核权威事实以 storeReview* 字段为准。
        redemption.setAuditBy(String.valueOf(storeUserId));
        redemption.setAuditTime(redemption.getStoreReviewTime());
        redemption.setAuditRemark(remark);
        redemption.setRevision(redemption.getRevision() == null ? 1 : redemption.getRevision() + 1);
        redemptionMapper.updateById(redemption);
        appendRedemptionLog(redemption.getId(), "approve".equals(action) ? "STORE_APPROVE" : "STORE_REJECT",
            REDEMPTION_PENDING_STORE_REVIEW, targetStatus, storeUserId, "store-app", remark);
        return toRedemptionVO(redemption, false);
    }

    /**
     * 审核不能只相信申请提交瞬间的进度。推荐订单退款、资格订单退款、用户改模式或门店停业后，
     * 原申请均不得继续推进到赠车。兑换目标以申请快照为准，避免后台后来调规则追溯改变既有机会。
     */
    private DistOwnerReferralProgram assertRedemptionStillEligible(DistFreeCarRedemption redemption) {
        DistOwnerReferralProgram program = programMapper.selectOne(new LambdaQueryWrapper<DistOwnerReferralProgram>()
            .eq(DistOwnerReferralProgram::getId, redemption.getProgramId()).last("FOR UPDATE"), false);
        // 申请提交后新增贷款时，沿用既有转换逻辑把未完成免费车权益转为免月供，
        // 审核随后会因模式已变化而拒绝，不会产生两套并行权益。
        program = reconcileActiveLoan(program);
        if (program == null || !"active".equals(program.getProgramStatus())
            || !MODE_FREE_CAR.equals(program.getRewardMode())
            || Integer.valueOf(1).equals(program.getFreeCarUsed())) {
            throw new ServiceException("当前推广方案不满足免费车兑换条件");
        }
        if (!Objects.equals(program.getQualificationOrderId(), redemption.getQualificationOrderId())) {
            throw new ServiceException("推广资格订单已变化，不能继续审核兑换申请");
        }
        CarOrder qualificationOrder = orderMapper.selectById(redemption.getQualificationOrderId());
        if (qualificationOrder == null || qualificationOrder.getDepositPaidTime() == null
            || qualificationOrder.getCancelledTime() != null
            || CarOrderStatus.CANCELED.equals(qualificationOrder.getOrderStatus())
            || CarOrderStatus.SKIPPED.equals(qualificationOrder.getOrderStatus())) {
            throw new ServiceException("推广资格订单已失效，不能继续审核兑换申请");
        }
        if (redemption.getTargetCountSnapshot() == null || redemption.getTargetCountSnapshot() <= 0
            || freeCarProgress(program.getId()) < redemption.getTargetCountSnapshot()) {
            throw new ServiceException("有效推广进度不足，不能继续审核兑换申请");
        }
        DistStore store = storeService.getById(redemption.getSelectedStoreId());
        if (store == null || !"0".equals(store.getStatus()) || !"signed".equals(store.getContractStatus())) {
            throw new ServiceException("用户选择的交付门店当前不可用，请退回申请后重新选择");
        }
        return program;
    }

    /** 锁定一份已核销资格，订单服务必须在同一事务内完成订单插入和资格绑定。 */
    @Transactional(rollbackFor = Exception.class)
    public DistFreeCarRedemption lockQualifiedForOrder(Long userId, Long redemptionId, Long storeId) {
        if (redemptionId == null) throw new ServiceException("免费车资格不能为空");
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getId, redemptionId)
                .eq(DistFreeCarRedemption::getApplicantUserId, userId)
                .last("FOR UPDATE"), false);
        if (redemption == null || !REDEMPTION_QUALIFIED.equals(redemption.getRedemptionStatus())) {
            throw new ServiceException("免费车资格不存在、已被占用或尚未核销");
        }
        if (!Objects.equals(redemption.getSelectedStoreId(), storeId)) {
            throw new ServiceException("免费车订单必须使用资格核销门店");
        }
        if (redemption.getPriceLimitCents() == null || redemption.getPriceLimitCents() <= 0L) {
            throw new ServiceException("免费车补贴额度快照缺失");
        }
        assertRedemptionStillEligible(redemption);
        return redemption;
    }

    /** 一份资格只能绑定一张订单，状态条件更新是并发下单的最终裁决点。 */
    @Transactional(rollbackFor = Exception.class)
    public void bindOrder(Long redemptionId, Long orderId) {
        if (redemptionMapper.update(null, new LambdaUpdateWrapper<DistFreeCarRedemption>()
            .eq(DistFreeCarRedemption::getId, redemptionId)
            .eq(DistFreeCarRedemption::getRedemptionStatus, REDEMPTION_QUALIFIED)
            .isNull(DistFreeCarRedemption::getGiftOrderId)
            .set(DistFreeCarRedemption::getGiftOrderId, orderId)
            .set(DistFreeCarRedemption::getRedemptionStatus, REDEMPTION_ORDER_LOCKED)
            .setSql("revision = COALESCE(revision, 0) + 1")) != 1) {
            throw new ServiceException("免费车资格已被其他订单占用，请刷新后重试");
        }
        appendRedemptionLog(redemptionId, "BIND_ORDER", REDEMPTION_QUALIFIED,
            REDEMPTION_ORDER_LOCKED, null, "order-service", "绑定免费车订单 " + orderId);
    }

    /** 企宗购车合同签署后资格正式使用，之后即使订单取消也不自动返还。 */
    @Transactional(rollbackFor = Exception.class)
    public void consumeForSignedOrder(Long orderId) {
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getGiftOrderId, orderId).last("FOR UPDATE"), false);
        if (redemption == null) throw new ServiceException("免费车订单未绑定购车资格");
        if (REDEMPTION_CONSUMED.equals(redemption.getRedemptionStatus())) return;
        if (!REDEMPTION_ORDER_LOCKED.equals(redemption.getRedemptionStatus())) {
            throw new ServiceException("免费车资格状态异常，不能完成合同签署");
        }
        LocalDateTime now = LocalDateTime.now();
        redemption.setRedemptionStatus(REDEMPTION_CONSUMED);
        redemption.setConsumedTime(now);
        redemption.setRevision(redemption.getRevision() == null ? 1 : redemption.getRevision() + 1);
        redemptionMapper.updateById(redemption);
        DistOwnerReferralProgram program = programMapper.selectOne(
            new LambdaQueryWrapper<DistOwnerReferralProgram>()
                .eq(DistOwnerReferralProgram::getId, redemption.getProgramId()).last("FOR UPDATE"), false);
        if (program == null) throw new ServiceException("免费车推广方案不存在");
        program.setFreeCarUsed(1);
        program.setRewardMode(MODE_CASH);
        program.setRevision(program.getRevision() + 1);
        program.setUpdateBy("free-car-contract");
        programMapper.updateById(program);
        appendRedemptionLog(redemption.getId(), "CONTRACT_CONSUME", REDEMPTION_ORDER_LOCKED,
            REDEMPTION_CONSUMED, null, "contract-service", "企宗购车合同已签署，资格正式使用");
    }

    /** 合同签署前取消订单时返还资格，已签合同的 consumed 状态不会被此方法释放。 */
    @Transactional(rollbackFor = Exception.class)
    public void releaseBeforeContract(Long orderId) {
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getGiftOrderId, orderId).last("FOR UPDATE"), false);
        if (redemption == null || !REDEMPTION_ORDER_LOCKED.equals(redemption.getRedemptionStatus())) return;
        if (redemptionMapper.update(null, new LambdaUpdateWrapper<DistFreeCarRedemption>()
            .eq(DistFreeCarRedemption::getId, redemption.getId())
            .eq(DistFreeCarRedemption::getRedemptionStatus, REDEMPTION_ORDER_LOCKED)
            .eq(DistFreeCarRedemption::getGiftOrderId, orderId)
            .set(DistFreeCarRedemption::getGiftOrderId, null)
            .set(DistFreeCarRedemption::getRedemptionStatus, REDEMPTION_QUALIFIED)
            .setSql("revision = COALESCE(revision, 0) + 1")) != 1) {
            throw new ServiceException("免费车资格状态已变化，不能自动返还");
        }
        appendRedemptionLog(redemption.getId(), "RELEASE_ORDER", REDEMPTION_ORDER_LOCKED,
            REDEMPTION_QUALIFIED, null, "order-service", "合同签署前取消订单 " + orderId + "，资格已返还");
    }

    public boolean hasBoundQualification(Long orderId) {
        return orderId != null && redemptionMapper.selectCount(new LambdaQueryWrapper<DistFreeCarRedemption>()
            .eq(DistFreeCarRedemption::getGiftOrderId, orderId)
            .in(DistFreeCarRedemption::getRedemptionStatus,
                REDEMPTION_ORDER_LOCKED, REDEMPTION_CONSUMED)) == 1;
    }

    public DistFreeCarRedemption findByOrderId(Long orderId) {
        if (orderId == null) return null;
        return redemptionMapper.selectOne(new LambdaQueryWrapper<DistFreeCarRedemption>()
            .eq(DistFreeCarRedemption::getGiftOrderId, orderId).last("LIMIT 1"), false);
    }

    /**
     * 免费车选车页读取已核销资格。这里只提供浏览上下文，真正下单仍必须通过
     * {@link #lockQualifiedForOrder(Long, Long, Long)} 在事务中再次锁定和校验。
     */
    @Transactional(readOnly = true)
    public DistFreeCarRedemption requireQualifiedForSelection(Long userId, Long redemptionId) {
        if (redemptionId == null) throw new ServiceException("免费车资格不能为空");
        DistFreeCarRedemption redemption = redemptionMapper.selectOne(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getId, redemptionId)
                .eq(DistFreeCarRedemption::getApplicantUserId, userId)
                .last("LIMIT 1"), false);
        if (redemption == null || !REDEMPTION_QUALIFIED.equals(redemption.getRedemptionStatus())
            || redemption.getGiftOrderId() != null) {
            throw new ServiceException("免费车资格不存在、已被占用或尚未核销");
        }
        if (redemption.getSelectedStoreId() == null
            || redemption.getPriceLimitCents() == null || redemption.getPriceLimitCents() <= 0L) {
            throw new ServiceException("免费车资格门店或补贴额度快照缺失");
        }
        return redemption;
    }

    private String normalizeApplicantName(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() < 2 || normalized.length() > 50) {
            throw new ServiceException("申请人姓名长度必须为2至50字");
        }
        return normalized;
    }

    private String normalizeApplicantPhone(String value) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() < 6 || normalized.length() > 20 || !normalized.matches("^[0-9+\\- ]+$")
            || normalized.replaceAll("\\D", "").length() < 6) {
            throw new ServiceException("联系电话格式不正确");
        }
        return normalized;
    }


    private void appendRedemptionLog(Long redemptionId, String action, String beforeStatus,
                                     String afterStatus, Long operatorUserId, String operatorName, String detail) {
        DistFreeCarRedemptionLog log = new DistFreeCarRedemptionLog();
        log.setRedemptionId(redemptionId);
        log.setAction(action);
        log.setBeforeStatus(beforeStatus);
        log.setAfterStatus(afterStatus);
        log.setOperatorUserId(operatorUserId);
        log.setOperatorName(operatorName);
        log.setDetail(detail == null || detail.length() <= 500 ? detail : detail.substring(0, 500));
        log.setCreateBy(operatorName);
        redemptionLogMapper.insert(log);
    }

    private DistOwnerReferralProgram ensureProgram(Long userId) {
        DistOwnerReferralProgram existing = findProgram(userId, false);
        DistUserRole role = userRoleService.getById(userId);
        if (existing != null) {
            boolean eligible = role != null && Boolean.TRUE.equals(role.getIsDistributor())
                && UserRoleDistributorStatus.EFFECTIVE.equals(role.getDistributorStatus())
                && role.getDistributorSourceOrderId() != null;
            CarOrder qualification = eligible ? orderMapper.selectById(role.getDistributorSourceOrderId()) : null;
            eligible = eligible && isActiveQualificationOrder(qualification);
            String status = eligible ? "active" : "suspended";
            if (!Objects.equals(existing.getProgramStatus(), status)
                || (eligible && !Objects.equals(existing.getQualificationOrderId(), qualification.getId()))) {
                existing.setProgramStatus(status);
                if (eligible) existing.setQualificationOrderId(qualification.getId());
                existing.setRevision(existing.getRevision() + 1);
                existing.setUpdateBy("qualification-reconcile");
                programMapper.updateById(existing);
            }
            return existing;
        }
        if (role == null || role.getDistributorSourceOrderId() == null) return null;
        CarOrder qualification = orderMapper.selectById(role.getDistributorSourceOrderId());
        if (!isActiveQualificationOrder(qualification)) return null;
        OwnerReferralRewardRuleVO rule = ruleConfigService.getEffectiveOwnerReferralRewardRule();
        DistOwnerReferralProgram program = new DistOwnerReferralProgram();
        program.setUserId(userId);
        program.setQualificationOrderId(qualification.getId());
        program.setRewardMode(MODE_UNSELECTED);
        program.setProgramStatus("active");
        program.setRuleVersion(RULE_VERSION);
        program.setTargetCount(rule.getFreeCarTargetCount() == null ? 10 : rule.getFreeCarTargetCount());
        program.setOrderRewardCents(value(rule.getReferralOrderRewardCents()));
        program.setDeliveryRewardCents(value(rule.getReferralDeliveryRewardCents()));
        program.setFreeCarPriceLimitCents(value(rule.getFreeCarPriceLimitCents()));
        program.setFreeCarUsed(0);
        program.setFreeCarAbandoned(0);
        program.setRevision(0);
        program.setCreateBy("qualification-saga");
        try {
            programMapper.insert(program);
            return program;
        } catch (DuplicateKeyException duplicate) {
            DistOwnerReferralProgram concurrent = findProgram(userId, false);
            if (concurrent != null) return concurrent;
            throw duplicate;
        }
    }

    /** 赠车订单没有定金；只有购车合同已完成签署时才可作为分销授权的业务前提。 */
    private boolean isActiveQualificationOrder(CarOrder order) {
        if (order == null || order.getCancelledTime() != null) {
            return false;
        }
        return order.getDepositPaidTime() != null
            || (PaymentType.FREE_CAR.equals(order.getPaymentType()) && order.getContractSignedTime() != null);
    }

    private DistOwnerReferralProgram reconcileActiveLoan(DistOwnerReferralProgram program) {
        if (program == null || !MODE_FREE_CAR.equals(program.getRewardMode())
            || !loanBenefitService.hasActiveLoanForRewards(program.getUserId())) return program;
        List<DistOwnerReferralEntitlement> freeEntitlements = entitlementMapper.selectList(
            new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
                .eq(DistOwnerReferralEntitlement::getProgramId, program.getId())
                .eq(DistOwnerReferralEntitlement::getRewardMode, MODE_FREE_CAR)
                .ne(DistOwnerReferralEntitlement::getEntitlementStatus, "void"));
        for (DistOwnerReferralEntitlement item : freeEntitlements) {
            item.setRewardMode(MODE_LOAN_OFFSET);
            item.setMilestoneCounted(0);
            item.setEntitlementStatus(item.getDeliveredTime() == null ? "loan_pending_delivery" : "loan_imported");
            entitlementMapper.updateById(item);
            CarOrder sourceOrder = orderMapper.selectById(item.getSourceOrderId());
            DistReferralRecord record = referralRecordService.getById(item.getReferralRecordId());
            if (sourceOrder != null && record != null) {
                loanBenefitService.freezeRewardMode(program.getUserId(), sourceOrder, record);
                if (item.getDeliveredTime() != null) loanBenefitService.onReferralDelivered(program.getUserId(), item.getSourceOrderId());
            }
        }
        program.setRewardMode(MODE_CASH);
        program.setFreeCarAbandoned(1);
        program.setRevision(program.getRevision() + 1);
        program.setUpdateBy("active-loan-transition");
        programMapper.updateById(program);
        return program;
    }

    private void classifyWaitingEntitlements(DistOwnerReferralProgram program, String mode) {
        List<DistOwnerReferralEntitlement> waiting = entitlementMapper.selectList(
            new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
                .eq(DistOwnerReferralEntitlement::getProgramId, program.getId())
                .eq(DistOwnerReferralEntitlement::getRewardMode, MODE_UNSELECTED));
        for (DistOwnerReferralEntitlement item : waiting) {
            item.setRewardMode(mode);
            DistReferralRecord record = referralRecordService.getById(item.getReferralRecordId());
            CarOrder order = orderMapper.selectById(item.getSourceOrderId());
            if (record == null || order == null) continue;
            if (MODE_CASH.equals(mode)) {
                createDepositIncome(item, record, order);
                if (item.getDeliveredTime() != null || order.getDeliveredTime() != null) {
                    item.setDeliveredTime(order.getDeliveredTime());
                    settleCashEntitlement(item, record, order);
                    item.setEntitlementStatus("cash_pending_finance");
                } else item.setEntitlementStatus("cash_pending_delivery");
            } else {
                boolean delivered = item.getDeliveredTime() != null || order.getDeliveredTime() != null;
                item.setDeliveredTime(delivered ? order.getDeliveredTime() : null);
                item.setMilestoneCounted(delivered ? 1 : 0);
                item.setEntitlementStatus(delivered ? "free_car_counted" : "free_car_pending_delivery");
            }
            syncRecordAtDeposit(record, program, mode);
            if (item.getDeliveredTime() != null) syncCompletedRecord(record, MODE_CASH.equals(mode));
            entitlementMapper.updateById(item);
        }
    }

    /**
     * 免费车只允许单向转奖励金：已交车的按权益快照整笔可提现，
     * 未交车的只生成首段冻结流水，不会因转换时点提前解冻。
     */
    private void convertFreeCarEntitlementsToCash(DistOwnerReferralProgram program) {
        List<DistOwnerReferralEntitlement> items = entitlementMapper.selectList(
            new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
                .eq(DistOwnerReferralEntitlement::getProgramId, program.getId())
                .eq(DistOwnerReferralEntitlement::getRewardMode, MODE_FREE_CAR)
                .ne(DistOwnerReferralEntitlement::getEntitlementStatus, "void"));
        for (DistOwnerReferralEntitlement item : items) {
            DistReferralRecord record = referralRecordService.getById(item.getReferralRecordId());
            CarOrder order = orderMapper.selectById(item.getSourceOrderId());
            if (record == null || order == null) continue;
            boolean delivered = item.getDeliveredTime() != null || order.getDeliveredTime() != null;
            item.setRewardMode(MODE_CASH);
            item.setMilestoneCounted(0);
            item.setRuleSnapshot("{\"version\":\"" + RULE_VERSION
                + "\",\"originalMode\":\"FREE_CAR\",\"convertedMode\":\"CASH\""
                + ",\"orderRewardCents\":" + value(item.getOrderRewardCents())
                + ",\"deliveryRewardCents\":" + value(item.getDeliveryRewardCents()) + "}");
            createDepositIncome(item, record, order);
            syncRecordAtDeposit(record, program, MODE_CASH);
            if (delivered) {
                item.setDeliveredTime(order.getDeliveredTime() == null ? item.getDeliveredTime() : order.getDeliveredTime());
                settleCashEntitlement(item, record, order);
                item.setEntitlementStatus("cash_pending_finance");
            } else {
                item.setEntitlementStatus("cash_pending_delivery");
            }
            item.setUpdateBy("free-car-to-cash");
            entitlementMapper.updateById(item);
        }
    }

    private void createDepositIncome(DistOwnerReferralEntitlement entitlement, DistReferralRecord record, CarOrder order) {
        createIncome(entitlement, record, order, "car_order_bonus",
            record.getBusinessNo() + ":v3:deposit", entitlement.getOrderRewardCents(), "pending", null);
    }

    private void settleCashEntitlement(DistOwnerReferralEntitlement entitlement, DistReferralRecord record, CarOrder order) {
        createDepositIncome(entitlement, record, order);
        DistReferralIncomeDetail deposit = incomeService.getOne(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, record.getBusinessNo() + ":v3:deposit").last("LIMIT 1"), false);
        if (deposit != null && "pending".equals(deposit.getIncomeStatus())) {
            // 两笔直推奖励在交付时一起满足业务条件；此时仍等待财务核税和付款，不能直接可提现。
            deposit.setIncomeStatus("available");
            deposit.setAvailableTime(order.getDeliveredTime());
            deposit.setSettledTime(null);
            incomeService.updateById(deposit);
        }
        createIncome(entitlement, record, order, "car_delivery_bonus",
            record.getBusinessNo() + ":v3:delivery", entitlement.getDeliveryRewardCents(),
            "available", order.getDeliveredTime());
        syncCompletedRecord(record, true);
    }

    private void createIncome(DistOwnerReferralEntitlement entitlement, DistReferralRecord record, CarOrder order,
                              String type, String businessNo, Long amount, String status, LocalDateTime availableTime) {
        if (incomeService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, businessNo)) > 0) return;
        DistReferralIncomeDetail income = new DistReferralIncomeDetail();
        income.setUserId(entitlement.getBeneficiaryUserId());
        income.setReferralRecordId(record.getId());
        income.setOrderId(order.getId());
        // 历史免费车权益转现金也固定到推广发生时的来源门店，店长变更后不转移历史收益。
        income.setStoreId(record.getReferrerStoreId());
        income.setIncomeType(type);
        income.setBusinessType("referral");
        income.setBusinessNo(businessNo);
        income.setAmountCents(value(amount));
        income.setIncomeStatus(status);
        income.setAvailableTime(availableTime);
        income.setSettledTime("settled".equals(status) ? availableTime : null);
        income.setSourceUserId(order.getCustomerUserId());
        income.setSourceRole("direct_promoter");
        income.setRuleSnapshot(entitlement.getRuleSnapshot());
        income.setCreateBy("referral-v3-event");
        try { incomeService.save(income); } catch (DuplicateKeyException ignored) { }
    }

    private void syncRecordAtDeposit(DistReferralRecord record, DistOwnerReferralProgram program, String mode) {
        record.setRewardMode(mode);
        record.setRuleVersion(RULE_VERSION);
        record.setOrderBonusCents(MODE_CASH.equals(mode) ? program.getOrderRewardCents() : 0L);
        record.setDeliveryBonusCents(MODE_CASH.equals(mode) ? program.getDeliveryRewardCents() : 0L);
        record.setTotalBonusCents(MODE_CASH.equals(mode)
            ? value(program.getOrderRewardCents()) + value(program.getDeliveryRewardCents()) : 0L);
        record.setOrderBonusPaid(0);
        record.setDeliveryBonusPaid(0);
        record.setBonusPaid(0);
        record.setStatus("deposit_paid");
        record.setSettleStatus(MODE_CASH.equals(mode) ? "frozen" : "benefit_pending");
        record.setRuleSnapshot(snapshot(program, mode));
        referralRecordService.updateById(record);
    }

    private void syncCompletedRecord(DistReferralRecord record, boolean cash) {
        record.setStatus("completed");
        record.setDeliveryTime(LocalDateTime.now());
        record.setOrderBonusPaid(cash ? 1 : 0);
        record.setDeliveryBonusPaid(cash ? 1 : 0);
        record.setBonusPaid(cash ? 1 : 0);
        // paidAt 只在财务实际付款时写入；交付只表示两笔奖励进入 available。
        record.setPaidAt(null);
        // cash=true 过去表示“交付即已付款”；现在现金奖励统一先进入待财务处理。
        record.setSettleStatus(cash ? "available" : "benefit_pending");
        record.setMilestoneCounted(cash ? 0 : 1);
        referralRecordService.updateById(record);
    }

    private void excludeGiftOrder(CarOrder order) {
        if (order == null || order.getId() == null) throw new ServiceException("赠车订单不存在");
        orderMapper.update(null, new LambdaUpdateWrapper<CarOrder>()
            .eq(CarOrder::getId, order.getId())
            .set(CarOrder::getCommissionEligible, false)
            .set(CarOrder::getCommissionExclusionReason, FREE_CAR_EXCLUSION));
        attributionSnapshotService.excludeAll("car_order_commission", order.getId(), FREE_CAR_EXCLUSION);
        financeComplianceService.invalidateCarOrderAllocations(order);
        reverseLegacyOrderLedgers(order);
        List<DistReferralIncomeDetail> incomes = incomeService.list(
            new LambdaQueryWrapper<DistReferralIncomeDetail>().eq(DistReferralIncomeDetail::getOrderId, order.getId())
                .in(DistReferralIncomeDetail::getIncomeStatus, "pending", "available", "settled"));
        for (DistReferralIncomeDetail income : incomes) {
            if ("settled".equals(income.getIncomeStatus())) createGiftRecovery(income, order.getId());
            else {
                income.setIncomeStatus("reversed");
                income.setReversedTime(LocalDateTime.now());
                incomeService.updateById(income);
            }
        }
        DistReferralRecord sourceRecord = referralRecordMapper.selectOne(
            new LambdaQueryWrapper<DistReferralRecord>().eq(DistReferralRecord::getOrderId, order.getId()).last("LIMIT 1"), false);
        if (sourceRecord != null) {
            sourceRecord.setMilestoneCounted(0);
            sourceRecord.setSettleStatus("reversed");
            referralRecordService.updateById(sourceRecord);
        }
    }

    private void createGiftRecovery(DistReferralIncomeDetail source, Long orderId) {
        String key = source.getBusinessNo() + ":FREE_CAR_RECOVERY";
        if (incomeService.count(new LambdaQueryWrapper<DistReferralIncomeDetail>()
            .eq(DistReferralIncomeDetail::getBusinessNo, key)) > 0) return;
        DistReferralIncomeDetail recovery = new DistReferralIncomeDetail();
        recovery.setUserId(source.getUserId());
        recovery.setReferralRecordId(source.getReferralRecordId());
        recovery.setOrderId(orderId);
        recovery.setIncomeType("debt_recovery");
        recovery.setBusinessType("reverse");
        recovery.setBusinessNo(key);
        recovery.setAmountCents(-Math.abs(value(source.getAmountCents())));
        recovery.setIncomeStatus("settled");
        recovery.setAvailableTime(LocalDateTime.now());
        recovery.setSettledTime(LocalDateTime.now());
        // 负向追偿必须落在原收益所属门店，不能使门店财务报表出现无归属的冲正流水。
        recovery.setStoreId(source.getStoreId());
        recovery.setSourceUserId(source.getSourceUserId());
        recovery.setSourceRole("free_car_recovery");
        recovery.setRuleSnapshot("{\"reason\":\"FREE_CAR_REDEMPTION\"}");
        recovery.setCreateBy("free-car-redemption");
        incomeService.save(recovery);
    }

    /** 兼容旧百分比分佣：未提现台账作废，已占用或已提现台账生成负向追偿流水。 */
    private void reverseLegacyOrderLedgers(CarOrder order) {
        List<DistFinanceLedger> ledgers = financeLedgerMapper.selectList(
            new LambdaQueryWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getSourceId, order.getId())
                .in(DistFinanceLedger::getSourceType, "car_order_commission", "car_order_service_fee")
                .ne(DistFinanceLedger::getLedgerStatus, "reversed")
                .last("FOR UPDATE"));
        for (DistFinanceLedger ledger : ledgers) {
            if (List.of("withdrawing", "withdrawn").contains(ledger.getLedgerStatus())) {
                String key = "free-car-recovery:ledger:" + ledger.getId();
                if (financeLedgerMapper.selectCount(new LambdaQueryWrapper<DistFinanceLedger>()
                    .eq(DistFinanceLedger::getIdempotencyKey, key)) > 0) continue;
                DistFinanceLedger recovery = new DistFinanceLedger();
                recovery.setLedgerNo("FLR" + IdUtils.fastSimpleUUID().substring(0, 18).toUpperCase());
                recovery.setIdempotencyKey(key);
                recovery.setLedgerType(ledger.getLedgerType());
                recovery.setBusinessType(ledger.getBusinessType());
                recovery.setSourceType("free_car_commission_recovery");
                recovery.setSourceId(ledger.getId());
                recovery.setSourceNo(order.getOrderNo());
                recovery.setBeneficiaryUserId(ledger.getBeneficiaryUserId());
                recovery.setBeneficiaryName(ledger.getBeneficiaryName());
                recovery.setStoreId(ledger.getStoreId());
                recovery.setMoneyEnvironment(ledger.getMoneyEnvironment());
                recovery.setAmountCents(-Math.abs(value(ledger.getAmountCents())));
                recovery.setLedgerStatus("available");
                recovery.setOccurredTime(LocalDateTime.now());
                recovery.setAvailableTime(LocalDateTime.now());
                recovery.setSnapshotJson("{\"reason\":\"FREE_CAR_REDEMPTION\",\"sourceLedgerId\":" + ledger.getId() + "}");
                recovery.setCreateBy("free-car-redemption");
                try { financeLedgerMapper.insert(recovery); } catch (DuplicateKeyException ignored) { }
                continue;
            }
            financeLedgerMapper.update(null, new LambdaUpdateWrapper<DistFinanceLedger>()
                .eq(DistFinanceLedger::getId, ledger.getId())
                .eq(DistFinanceLedger::getLedgerStatus, ledger.getLedgerStatus())
                .set(DistFinanceLedger::getLedgerStatus, "reversed")
                .set(DistFinanceLedger::getReversalReason, FREE_CAR_EXCLUSION)
                .set(DistFinanceLedger::getReversedBy, "free-car-redemption")
                .set(DistFinanceLedger::getReversedTime, LocalDateTime.now()));
        }
    }

    private AppReferralIncomeVO.ProgramVO buildProgramVO(DistOwnerReferralProgram program) {
        boolean activeLoan = loanBenefitService.hasActiveLoanForRewards(program.getUserId());
        String currentMode = program.getRewardMode() == null ? MODE_UNSELECTED : program.getRewardMode();
        long count = entitlementMapper.selectCount(new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
            .eq(DistOwnerReferralEntitlement::getProgramId, program.getId())
            .ne(DistOwnerReferralEntitlement::getEntitlementStatus, "void"));
        boolean redemptionSubmitted = redemptionMapper.selectCount(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getProgramId, program.getId())) > 0;
        int progress = freeCarProgress(program.getId());
        int targetCount = program.getTargetCount() == null ? 0 : program.getTargetCount();
        boolean reachedTarget = progress >= targetCount;
        List<String> modes;
        if (activeLoan) {
            modes = List.of(MODE_LOAN_OFFSET);
        } else if (MODE_UNSELECTED.equals(currentMode)) {
            modes = List.of(MODE_CASH, MODE_FREE_CAR);
        } else if (MODE_FREE_CAR.equals(currentMode)) {
            modes = redemptionSubmitted || reachedTarget ? List.of(MODE_FREE_CAR) : List.of(MODE_FREE_CAR, MODE_CASH);
        } else {
            modes = List.of(MODE_CASH);
        }
        String effectiveMode = activeLoan ? MODE_LOAN_OFFSET : currentMode;
        boolean eligible = "active".equals(program.getProgramStatus());
        // 转换入口与服务端 selectMode 的拒绝条件保持一致，避免 App 展示可操作入口后被接口拒绝。
        String conversionRejectReason = !eligible ? "推广资格定金已退款或资格已冻结"
            : activeLoan ? "存在有效贷款，收益优先抵扣月供"
            : !MODE_FREE_CAR.equals(currentMode) ? "当前未选择免费全款车方案"
            : reachedTarget ? "已达到10台免费车目标，不能再改为奖励金"
            : redemptionSubmitted ? "已提交免费车兑换申请，不能再转为奖励金" : null;
        return AppReferralIncomeVO.ProgramVO.builder().eligible(eligible)
            .qualificationOrderId(program.getQualificationOrderId()).rewardMode(effectiveMode)
            .availableModes(eligible ? modes : List.of()).modeLocked(
                !MODE_UNSELECTED.equals(currentMode) || count > 0)
            .canConvertFreeCarToCash(conversionRejectReason == null)
            .freeCarProgress(progress)
            .freeCarRemainingCount(Math.max(0, targetCount - progress))
            .conversionRejectReason(conversionRejectReason)
            .lockReason(!eligible ? "推广资格定金已退款或资格已冻结"
                : activeLoan ? "存在有效贷款，收益优先抵扣月供"
                : MODE_CASH.equals(currentMode) ? "奖励金方案不能改回免费全款车"
                : reachedTarget ? "已达到10台免费车目标，不能再改为奖励金"
                : redemptionSubmitted ? "已提交免费车兑换申请，不能再改为奖励金"
                : count > 0 ? "已有有效转介绍，当前方案按订单快照执行" : null)
            .revision(program.getRevision()).ruleVersion(program.getRuleVersion()).build();
    }

    private int freeCarPendingCount(Long programId) {
        long count = entitlementMapper.selectCount(new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
            .eq(DistOwnerReferralEntitlement::getProgramId, programId)
            .eq(DistOwnerReferralEntitlement::getRewardMode, MODE_FREE_CAR)
            .eq(DistOwnerReferralEntitlement::getEntitlementStatus, "free_car_pending_delivery"));
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    private AppReferralIncomeVO.RedemptionVO buildRedemptionVO(DistOwnerReferralProgram program) {
        if (program == null) return null;
        // 兑换申请属于具体的 V3 方案。按用户全局查询会让历史方案的记录遮蔽当前方案的达标资格，
        // 最终把本应显示的“选择门店并申请兑换”错误降级成“继续推介”。
        DistFreeCarRedemption latest = latestRedemption(program.getUserId(), program.getId());
        if (latest != null) {
            AppReferralIncomeVO.RedemptionVO result = toRedemptionVO(latest, false);
            // 退回记录只有在当前方案仍是免费车且机会未使用时才允许重新申请。
            result.setCanApply(Boolean.TRUE.equals(result.getCanApply())
                && MODE_FREE_CAR.equals(program.getRewardMode())
                && !Integer.valueOf(1).equals(program.getFreeCarUsed()));
            return result;
        }
        int targetCount = program.getTargetCount() == null ? 10 : Math.max(program.getTargetCount(), 1);
        return AppReferralIncomeVO.RedemptionVO.builder()
            .canApply(MODE_FREE_CAR.equals(program.getRewardMode())
                && freeCarProgress(program.getId()) >= targetCount
                && !Integer.valueOf(1).equals(program.getFreeCarUsed()))
            .canShowCode(false).build();
    }

    private AppReferralIncomeVO.RedemptionVO toRedemptionVO(DistFreeCarRedemption item, boolean verified) {
        String status = item.getRedemptionStatus();
        return AppReferralIncomeVO.RedemptionVO.builder().id(item.getId())
            .applicationNo(item.getApplicationNo()).status(status).statusText(redemptionStatusText(status))
            .giftOrderId(item.getGiftOrderId())
            .storeId(item.getSelectedStoreId()).storeName(item.getSelectedStoreName())
            .applicantName(item.getApplicantName()).applicantPhone(item.getApplicantPhone())
            .subsidyCapCents(item.getPriceLimitCents()).qualifiedTime(item.getQualifiedTime())
            .rejectReason(item.getStoreReviewRemark())
            .codeExpireTime(item.getCodeExpireTime()).verifiedTime(item.getVerifiedTime())
            .canApply(REDEMPTION_STORE_REJECTED.equals(status))
            .canShowCode(List.of(REDEMPTION_STORE_APPROVED, REDEMPTION_CODE_ISSUED).contains(status))
            .canPurchase(REDEMPTION_QUALIFIED.equals(status))
            .build();
    }

    private DistFreeCarRedemption requireValidCodeForStore(Long storeUserId, String code, Long expectedId) {
        DistUser storeUser = requireStoreUser(storeUserId);
        if (expectedId == null) throw new ServiceException("兑换申请不能为空");
        List<DistFreeCarRedemption> candidates = redemptionMapper.selectList(
            new LambdaQueryWrapper<DistFreeCarRedemption>()
                .eq(DistFreeCarRedemption::getSelectedStoreId, storeUser.getStoreId())
                .eq(DistFreeCarRedemption::getId, expectedId)
                .eq(DistFreeCarRedemption::getRedemptionStatus, REDEMPTION_CODE_ISSUED)
                .gt(DistFreeCarRedemption::getCodeExpireTime, LocalDateTime.now())
                // 同一动态码并发核销时串行锁定兑换记录，确保只有一个请求推进资格状态。
                .last("FOR UPDATE"));
        for (DistFreeCarRedemption item : candidates) {
            if (Objects.equals(item.getCodeHash(), hash(item.getId() + ":" + code.trim()))) return item;
        }
        throw new ServiceException("核销码无效、已过期或不属于当前门店");
    }

    private DistOwnerReferralProgram findProgram(Long userId, boolean lock) {
        LambdaQueryWrapper<DistOwnerReferralProgram> query = new LambdaQueryWrapper<DistOwnerReferralProgram>()
            .eq(DistOwnerReferralProgram::getUserId, userId);
        if (lock) query.last("FOR UPDATE");
        else query.last("LIMIT 1");
        return programMapper.selectOne(query, false);
    }

    private DistOwnerReferralProgram lockProgram(Long userId) { return findProgram(userId, true); }

    private DistOwnerReferralEntitlement findEntitlement(Long orderId, boolean lock) {
        LambdaQueryWrapper<DistOwnerReferralEntitlement> query =
            new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
                .eq(DistOwnerReferralEntitlement::getSourceOrderId, orderId);
        if (lock) query.last("FOR UPDATE"); else query.last("LIMIT 1");
        return entitlementMapper.selectOne(query, false);
    }

    private DistFreeCarRedemption latestRedemption(Long userId, Long programId) {
        return redemptionMapper.selectOne(new LambdaQueryWrapper<DistFreeCarRedemption>()
            .eq(programId != null, DistFreeCarRedemption::getProgramId, programId)
            .eq(DistFreeCarRedemption::getApplicantUserId, userId)
            .orderByDesc(DistFreeCarRedemption::getId).last("LIMIT 1"), false);
    }

    private int freeCarProgress(Long programId) {
        return Math.toIntExact(entitlementMapper.selectCount(
            new LambdaQueryWrapper<DistOwnerReferralEntitlement>()
                .eq(DistOwnerReferralEntitlement::getProgramId, programId)
                .eq(DistOwnerReferralEntitlement::getRewardMode, MODE_FREE_CAR)
                .eq(DistOwnerReferralEntitlement::getMilestoneCounted, 1)
                .eq(DistOwnerReferralEntitlement::getEntitlementStatus, "free_car_counted")));
    }

    private String statusAtDeposit(String mode) {
        return switch (mode) {
            case MODE_CASH -> "cash_pending_delivery";
            case MODE_FREE_CAR -> "free_car_pending_delivery";
            case MODE_LOAN_OFFSET -> "loan_pending_delivery";
            default -> "waiting_mode";
        };
    }

    private String snapshot(DistOwnerReferralProgram program, String mode) {
        return "{\"version\":\"owner_referral_v3\",\"mode\":\"" + mode
            + "\",\"orderRewardCents\":" + value(program.getOrderRewardCents())
            + ",\"deliveryRewardCents\":" + value(program.getDeliveryRewardCents())
            + ",\"targetCount\":" + program.getTargetCount() + "}";
    }

    private LocalDateTime cutoverTime() {
        String configured = sysConfigService.selectConfigByKey(CUTOVER_KEY);
        if (configured == null || configured.isBlank()) return DEFAULT_CUTOVER;
        try {
            return LocalDateTime.parse(configured.trim().replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (RuntimeException error) {
            throw new ServiceException("车主推荐V3切换时间配置不合法");
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256不可用", impossible);
        }
    }

    private long value(Long amount) { return amount == null ? 0L : amount; }
}
