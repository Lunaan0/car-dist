package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

/**
 * 门店新人申请的站内提醒。
 *
 * <p>申请本身的事务成功提交后才会发送通知；通知异常由统一消息服务吞掉并记录，不能回滚申请。
 * outId 固定由申请类型、申请人和本次申请时间组成，因此同次接口重放只会保留一条消息，拒绝后重新申请
 * 因申请时间不同会得到一条新的待读消息。</p>
 */
@Service
@RequiredArgsConstructor
public class StorePersonnelApplicationNotificationService {

    public static final String SCENE_CODE = "store_staff_application";
    public static final String MARKETING_MANAGER_RESULT_SCENE_CODE = "marketing_manager_application_result";
    public static final String AGENT_UPGRADE_SUBMITTED_SCENE_CODE = "store_agent_upgrade_submitted";
    public static final String AGENT_UPGRADE_APPROVED_SCENE_CODE = "store_agent_upgrade_approved";
    public static final String AGENT_UPGRADE_REJECTED_SCENE_CODE = "store_agent_upgrade_rejected";

    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;
    private final BusinessOutboxService outboxService;
    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;

    /** 门店代理升级申请通知；通知失败由统一 Outbox 留痕，不回滚申请事实。 */
    public void notifyAgentUpgradeSubmitted(DistUser manager, com.ruoyi.backend.entity.domain.DistStoreAgentUpgradeApplication application) {
        if (manager == null || application == null || manager.getId() == null) return;
        outboxService.appendPersonalSceneTemplatePublish("store_agent_upgrade", application.getId(),
            AGENT_UPGRADE_SUBMITTED_SCENE_CODE, manager.getId(), "store-agent-upgrade:submitted:" + application.getId(),
            Map.of("storeName", StringUtils.defaultIfBlank(manager.getRealName(), "门店"), "qualifiedOrderCount", String.valueOf(application.getQualifiedOrderCount())),
            "DIST_USER", manager.getId());
        businessNoticeBridgeService.publish(AGENT_UPGRADE_SUBMITTED_SCENE_CODE,
            "store-agent-upgrade:submitted:" + application.getId(), "门店代理升级申请",
            "门店已提交代理升级申请，请及时审核。", application.getStoreId(), "STORE_AGENT_UPGRADE:" + application.getId());
    }

    public void notifyAgentUpgradeDecision(DistUser manager, com.ruoyi.backend.entity.domain.DistStoreAgentUpgradeApplication application,
                                           boolean approved, String reason) {
        if (manager == null || application == null || manager.getId() == null) return;
        outboxService.appendPersonalSceneTemplatePublish("store_agent_upgrade", application.getId(),
            approved ? AGENT_UPGRADE_APPROVED_SCENE_CODE : AGENT_UPGRADE_REJECTED_SCENE_CODE, manager.getId(),
            "store-agent-upgrade:" + (approved ? "approved" : "rejected") + ":" + application.getId(),
            Map.of("reviewResult", approved ? "审核通过，代理账号已创建" : "审核驳回：" + StringUtils.defaultIfBlank(reason, "请查看申请详情")),
            "DIST_USER", manager.getId());
        businessNoticeBridgeService.publish(approved ? AGENT_UPGRADE_APPROVED_SCENE_CODE : AGENT_UPGRADE_REJECTED_SCENE_CODE,
            "store-agent-upgrade:" + (approved ? "approved" : "rejected") + ":" + application.getId(),
            approved ? "代理升级审核通过" : "代理升级审核驳回",
            approved ? "您的代理升级申请已通过，代理账号已创建。" : "您的代理升级申请未通过：" + StringUtils.defaultIfBlank(reason, "请查看申请详情"),
            application.getStoreId(), "STORE_AGENT_UPGRADE:" + application.getId());
    }

    public void notifyAgentUpgradePasswordSetupFailed(DistUser manager, com.ruoyi.backend.entity.domain.DistStoreAgentUpgradeApplication application) {
        if (application == null || application.getId() == null) return;
        outboxService.appendPersonalSceneTemplatePublish("store_agent_upgrade", application.getId(),
            "store_agent_upgrade_password_setup_failed", manager == null ? null : manager.getId(),
            "store-agent-upgrade:sms-failed:" + application.getId(),
            Map.of("applicationId", String.valueOf(application.getId())), "DIST_STORE", application.getStoreId());
    }

    public void notifyPendingApplication(DistUser applicant, boolean salesSupervisor,
                                         LocalDateTime applicationTime) {
        if (applicant == null || applicant.getId() == null || applicant.getStoreId() == null) {
            return;
        }
        DistStore store = distStoreService.getById(applicant.getStoreId());
        if (store == null || !"0".equals(store.getStatus()) || store.getUserId() == null) {
            return;
        }
        DistUser manager = distUserService.getById(store.getUserId());
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(manager.getStatus())) {
            return;
        }
        String type = salesSupervisor ? "sales_supervisor" : "salesman";
        long appliedAt = applicationTime == null ? System.currentTimeMillis()
            : applicationTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        // 申请状态与通知事件必须原子提交；直接调用通知服务会在事务提交后崩溃时丢失提醒。
        String outId = "staff:" + type + ':' + applicant.getId() + ':' + appliedAt;
        outboxService.appendPersonalSceneTemplatePublish("store_personnel_application", applicant.getId(), SCENE_CODE,
            manager.getId(), outId, Map.of(
                "applicantName", maskName(applicant),
                "applicationRole", salesSupervisor ? "销售主管" : "业务员",
                "storeName", StringUtils.defaultIfBlank(store.getStoreName(), "当前门店")), "DIST_USER", applicant.getId());
    }

    /**
     * 营销主管审核结果是提交后的旁路通知。审批、合同待签状态和审计记录已在调用方事务中落库，
     * 这里只追加不可变 Outbox 事实，不能直接调用通知渠道。
     */
    public void notifyMarketingManagerDecision(DistUser applicant, boolean approved, String reason) {
        if (applicant == null || applicant.getId() == null) {
            return;
        }
        String action = approved ? "approved" : "rejected";
        String reviewRemark = approved
            ? "门店已通过您的营销主管申请，请完成劳务合作协议签署后正式生效。"
            : "您的营销主管申请未通过。" + StringUtils.defaultIfBlank(reason, "请查看申请详情后重新提交。");
        String outId = "marketing-manager:" + action + ':' + applicant.getId() + ':'
            + System.currentTimeMillis();
        outboxService.appendPersonalSceneTemplatePublish("marketing_manager_application", applicant.getId(),
            MARKETING_MANAGER_RESULT_SCENE_CODE, applicant.getId(), outId, Map.of(
                "reviewResult", approved ? "审核通过" : "审核驳回",
                "reviewRemark", reviewRemark), "DIST_USER", applicant.getId());
    }

    private String maskName(DistUser user) {
        String name = StringUtils.defaultIfBlank(user.getRealName(), user.getUsername());
        if (StringUtils.isBlank(name)) {
            return "新用户";
        }
        return name.length() == 1 ? name + '*' : name.substring(0, 1) + "*";
    }
}
