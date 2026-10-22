package com.ruoyi.server.service;

import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserRoleType;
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

    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;
    private final IBusinessOutboxService outboxService;
    private final SysBusinessNoticeBridgeService businessNoticeBridgeService;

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
