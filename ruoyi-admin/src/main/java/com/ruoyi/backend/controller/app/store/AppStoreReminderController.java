package com.ruoyi.backend.controller.app.store;

import com.ruoyi.backend.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.backend.service.AppStoreReminderService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端提醒接口。
 */
@Tag(name = "门店端提醒", description = "店长查看门店客户的保养提醒等待跟进事项")
@RestController
@RequestMapping("/app/store")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreReminderController {

    private final AppStoreReminderService storeReminderService;

    @Operation(summary = "查询门店保养提醒",
        description = "按当前店长所属门店返回保养提醒列表。当前业务库没有独立的保养到期日期，因此列表基于车辆档案中的剩余保养里程分档返回，供门店做客户回访跟进。")
    @GetMapping("/maintenance-reminders")
    public AjaxResult maintenanceReminders(@Valid AppStoreMaintenanceReminderQueryDTO queryDTO) {
        return AjaxResult.success(storeReminderService.listMaintenanceReminders(getRequiredDistUserId(), queryDTO));
    }
}
