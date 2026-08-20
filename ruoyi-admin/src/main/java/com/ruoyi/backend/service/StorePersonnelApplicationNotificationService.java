package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;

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

    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;
    private final DistMessageNotifyService messageNotifyService;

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
        String title = salesSupervisor ? "新的销售主管申请" : "新的业务员申请";
        String content = maskName(applicant) + "申请加入" + StringUtils.defaultIfBlank(store.getStoreName(), "当前门店")
            + "，请进入人员列表审核。";
        messageNotifyService.publishPersonalInAppNotification(SCENE_CODE, manager.getId(),
            "staff:" + type + ':' + applicant.getId() + ':' + appliedAt, title, content);
    }

    private String maskName(DistUser user) {
        String name = StringUtils.defaultIfBlank(user.getRealName(), user.getUsername());
        if (StringUtils.isBlank(name)) {
            return "新用户";
        }
        return name.length() == 1 ? name + '*' : name.substring(0, 1) + "*";
    }
}
