package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.entity.vo.AppReferralManagerVO;
import com.ruoyi.backend.entity.vo.AppManagerTeamOrderVO;
import com.ruoyi.backend.entity.dto.MarketingManagerStoreApplyDTO;
import com.ruoyi.backend.entity.dto.ReferralLoanApplicationDTO;
import com.ruoyi.backend.entity.dto.AppReferralRewardModeDTO;
import com.ruoyi.backend.entity.dto.AppReferralWithdrawalCreateDTO;
import com.ruoyi.backend.entity.dto.AppFreeCarApplyDTO;
import com.ruoyi.backend.entity.dto.AppFreeCarVerifyDTO;
import com.ruoyi.backend.entity.dto.AppFreeCarDeliverDTO;
import com.ruoyi.backend.entity.dto.AppUserBankCardBindDTO;
import com.ruoyi.backend.service.MarketingManagerOnboardingService;
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.IncomeCompatibilityService;
import com.ruoyi.backend.service.LoanReferralBenefitService;
import com.ruoyi.backend.service.OwnerReferralProgramService;
import com.ruoyi.backend.service.OwnerReferralWithdrawalService;
import com.ruoyi.backend.service.IDistUserBankCardService;
import com.ruoyi.backend.service.ReferralRelationshipService;
import static com.ruoyi.backend.utils.AppSecurityUtils.getAppLoginUser;
import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;

@Tag(name = "AppReferral", description = "App 推广收益接口")
@RestController
@RequestMapping("/app/referral")
@RequiredArgsConstructor
public class AppReferralController {

    private final IDistReferralRewardService distReferralRewardService;
    private final IDeliveryRuleConfigService deliveryRuleConfigService;
    private final IncomeCompatibilityService incomeCompatibilityService;
    private final ReferralRelationshipService referralRelationshipService;
    private final MarketingManagerOnboardingService marketingManagerOnboardingService;
    private final LoanReferralBenefitService loanReferralBenefitService;
    @Autowired
    private OwnerReferralProgramService ownerReferralProgramService;
    @Autowired
    private OwnerReferralWithdrawalService ownerReferralWithdrawalService;
    @Autowired
    private IDistUserBankCardService bankCardService;

    @Operation(summary = "查询车主转介绍奖励金额", description = "查询 App 端展示车主转介绍奖励时使用的有效金额；后台开关关闭时返回默认金额，开启时返回后台配置金额。")
    @GetMapping("/reward-rule")
    public AjaxResult getRewardRule() {
        OwnerReferralRewardRuleVO rewardRule = deliveryRuleConfigService.getEffectiveOwnerReferralRewardRule();
        return AjaxResult.success(rewardRule);
    }

    @Operation(summary = "查询收益兼容矩阵")
    @GetMapping("/income-compatibility")
    public AjaxResult incomeCompatibility() {
        return AjaxResult.success(incomeCompatibilityService.matrix());
    }

    @Operation(summary = "查询推广收益详情", description = "查询当前 App 用户的推广收益汇总、身份状态、里程碑进度和奖励规则。")
    @GetMapping("/income")
    public AjaxResult getIncome() {
        Long distUserId = getRequiredDistUserId();
        AppReferralIncomeVO incomeInfo = distReferralRewardService.getIncomeInfo(distUserId);
        if (incomeInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(incomeInfo);
    }

    @Operation(summary = "选择或转换车主收益模式")
    @PutMapping("/reward-mode")
    public AjaxResult updateRewardMode(@Valid @RequestBody AppReferralRewardModeDTO dto) {
        return AjaxResult.success(ownerReferralProgramService.selectMode(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "查询推广收益提现银行卡")
    @GetMapping("/withdrawals/bank-card")
    public AjaxResult getWithdrawalBankCard() {
        return AjaxResult.success(bankCardService.getCurrentBankCard(getRequiredDistUserId()));
    }

    @Operation(summary = "绑定或更换推广收益提现银行卡")
    @PutMapping("/withdrawals/bank-card")
    public AjaxResult bindWithdrawalBankCard(@Valid @RequestBody AppUserBankCardBindDTO dto) {
        return AjaxResult.success(bankCardService.bindCurrentBankCard(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "发送提现银行卡验证码")
    @PostMapping("/withdrawals/bank-card/sms-code")
    public AjaxResult sendWithdrawalBankCardSmsCode() {
        bankCardService.sendBindingSmsCode(getRequiredDistUserId());
        return AjaxResult.success();
    }

    @Operation(summary = "按用户输入金额提交推广收益提现")
    @PostMapping("/withdrawals")
    public AjaxResult createWithdrawal(@Valid @RequestBody AppReferralWithdrawalCreateDTO dto) {
        try {
            return AjaxResult.success(ownerReferralWithdrawalService.create(getRequiredDistUserId(), dto));
        } catch (OwnerReferralWithdrawalService.BalanceChangedException changed) {
            return AjaxResult.error(changed.getMessage(),
                java.util.Map.of("availableCents", changed.getAvailableCents()));
        }
    }

    @Operation(summary = "分页查询推广收益提现记录")
    @GetMapping("/withdrawals")
    public AjaxResult withdrawalHistory(@RequestParam(defaultValue = "1") Integer pageNum,
                                        @RequestParam(defaultValue = "20") Integer pageSize) {
        return AjaxResult.success(ownerReferralWithdrawalService.history(
            getRequiredDistUserId(), pageNum, pageSize));
    }

    @Operation(summary = "查询免费车可交付门店")
    @GetMapping("/free-car/stores")
    public AjaxResult listFreeCarStores() {
        return AjaxResult.success(ownerReferralProgramService.listSelectableStores());
    }

    @Operation(summary = "提交免费全款车兑换申请")
    @PostMapping("/free-car/redemptions")
    public AjaxResult applyFreeCar(@Valid @RequestBody AppFreeCarApplyDTO dto) {
        return AjaxResult.success(ownerReferralProgramService.applyRedemption(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "生成五分钟有效的免费车核销码")
    @PostMapping("/free-car/redemptions/code")
    public AjaxResult issueFreeCarCode() {
        return AjaxResult.success(ownerReferralProgramService.issueCode(getRequiredDistUserId()));
    }

    @Operation(summary = "选定门店核验免费车核销码")
    @PostMapping("/free-car/redemptions/verify")
    public AjaxResult verifyFreeCarCode(@Valid @RequestBody AppFreeCarVerifyDTO dto) {
        return AjaxResult.success(ownerReferralProgramService.verifyForStore(
            getRequiredDistUserId(), dto.getCode()));
    }

    @Operation(summary = "选定门店登记免费车交付")
    @PostMapping("/free-car/redemptions/{id}/deliver")
    public AjaxResult deliverFreeCar(@PathVariable Long id,
                                     @Valid @RequestBody AppFreeCarDeliverDTO dto) {
        dto.setRedemptionId(id);
        return AjaxResult.success(ownerReferralProgramService.deliver(getRequiredDistUserId(), dto));
    }

    @Operation(summary = "查询推荐权益可选贷款车辆", description = "按一期月供抵扣或整车贷款结清类型，查询当前车主仍可办理的贷款车辆原始数据。")
    @GetMapping("/loan-options")
    public AjaxResult getLoanOptions(@RequestParam String redemptionType) {
        return AjaxResult.success(loanReferralBenefitService.listEligibleLoanOptions(
            getRequiredDistUserId(), redemptionType));
    }

    @Operation(summary = "申请抵扣一期月供", description = "为当前用户指定的已交付推荐记录选择贷款车辆，并提交一期月供抵扣金融审核。")
    @PostMapping("/records/{recordId}/monthly-offset-applications")
    public AjaxResult submitMonthlyOffset(@PathVariable Long recordId,
                                           @Valid @RequestBody ReferralLoanApplicationDTO dto) {
        loanReferralBenefitService.submitMonthlyOffset(
            getRequiredDistUserId(), recordId, dto.getLoanOrderId());
        return AjaxResult.success();
    }

    @Operation(summary = "申请结清整车贷款", description = "达到十单里程碑后选择当前用户的一台有效贷款车辆，并提交终身一次的整车贷款结清审核。")
    @PostMapping("/milestone/settlement-applications")
    public AjaxResult submitSettlement(@Valid @RequestBody ReferralLoanApplicationDTO dto) {
        loanReferralBenefitService.submitSettlementApplication(
            getRequiredDistUserId(), dto.getLoanOrderId());
        return AjaxResult.success();
    }

    @Operation(summary = "分页查询推荐记录", description = "分页查询当前 App 用户自己的推荐购车和推荐门店记录，支持按待转化、已成交阶段及关键词筛选。")
    @GetMapping("/records")
    public AjaxResult getRecords(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String keyword) {
        Long distUserId = getRequiredDistUserId();
        IPage<AppReferralIncomeVO.ReferralRecordVO> page = distReferralRewardService.listReferralRecords(
            distUserId, pageNum, pageSize, stage, keyword);
        return AjaxResult.success(page);
    }

    @Operation(summary = "查询营销主管页面", description = "查询当前 App 用户营销主管页面的动态状态、团队概览和分支奖励。")
    @GetMapping("/manager")
    public AjaxResult getManager() {
        Long distUserId = getRequiredDistUserId();
        AppReferralManagerVO managerInfo = distReferralRewardService.getManagerInfo(distUserId);
        if (managerInfo == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(managerInfo);
    }

    @Operation(summary = "查询营销主管可申请门店", description = "车主返回全部启用且可审核门店，业务员只返回当前所属门店。")
    @GetMapping("/manager/stores")
    public AjaxResult listManagerStores() {
        return AjaxResult.success(marketingManagerOnboardingService.listSelectableStores(
            getRequiredDistUserId()));
    }

    @Operation(summary = "查询营销主管申请状态", description = "查询资格、所选门店、审核结果和是否可查看团队。")
    @GetMapping("/manager/application")
    public AjaxResult getManagerApplication() {
        return AjaxResult.success(marketingManagerOnboardingService.getApplication(
            getRequiredDistUserId()));
    }

    @Operation(summary = "提交营销主管申请", description = "选择门店公司后提交审核；审核通过即生效，不创建合同或切换基础账号。")
    @PostMapping("/manager/application")
    public AjaxResult submitManagerApplication(@Valid @RequestBody MarketingManagerStoreApplyDTO dto) {
        return AjaxResult.success(marketingManagerOnboardingService.submitApplication(
            getRequiredDistUserId(), dto));
    }

    @Operation(summary = "分页查询营销主管团队成员", description = "按推广链和平级截流规则返回车主与业务员，支持姓名、角色和层级筛选。")
    @GetMapping("/manager/members")
    public AjaxResult getManagerTeamMembers(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roleType,
            @RequestParam(required = false) String depthScope) {
        return AjaxResult.success(distReferralRewardService.listManagerTeamMembers(
            getRequiredDistUserId(), pageNum, pageSize, keyword, roleType, depthScope));
    }

    @Operation(summary = "分页查看营销主管团队购车订单", description = "仅已通过门店审核且任职有效的营销主管可查看其全部下级团队订单摘要。")
    @GetMapping("/manager/orders")
    public AjaxResult getManagerTeamOrders(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize) {
        IPage<AppManagerTeamOrderVO> page = distReferralRewardService.listManagerTeamOrders(
            getRequiredDistUserId(), pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @Operation(summary = "查询推荐关系", description = "查询当前车主或业务员的直接推荐和延伸推荐关系；业务员可查询关系范围内指定车主的直接下级及其推广收益，用于页面内展开展示，不展示组织层级或六级分佣数据。")
    @GetMapping("/relationships")
    public AjaxResult getRelationships(@RequestParam(required = false) Long focusUserId) {
        var loginUser = getAppLoginUser();
        return AjaxResult.success(referralRelationshipService.getRelationship(
            getRequiredDistUserId(), focusUserId,
            loginUser == null ? null : loginUser.getAppRole()));
    }
}
