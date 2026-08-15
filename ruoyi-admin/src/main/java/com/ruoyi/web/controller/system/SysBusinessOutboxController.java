package com.ruoyi.web.controller.system;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.BusinessOutbox;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.common.core.domain.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务事件死信的人工处置入口。
 *
 * <p>死信表示自动重试已达到上限，继续重试前必须由具备系统级权限的人员核对业务事实。
 * 该控制器不允许修改事件正文、幂等键或聚合顺序，只能将既有死信放回待投递队列。</p>
 */
@RestController
@RequestMapping("/system/business-outbox")
@RequiredArgsConstructor
public class SysBusinessOutboxController {

    private final BusinessOutboxService businessOutboxService;

    @GetMapping("/dead-letters")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:list')")
    public AjaxResult pageDeadLetters(@RequestParam(defaultValue = "1") Integer pageNum,
                                      @RequestParam(defaultValue = "20") Integer pageSize) {
        IPage<BusinessOutbox> page = businessOutboxService.pageDeadLetters(pageNum, pageSize);
        return AjaxResult.success(page);
    }

    @PutMapping("/dead-letters/{id}/retry")
    @PreAuthorize("@ss.hasPermi('system:businessOutbox:retry')")
    public AjaxResult retryDeadLetter(@PathVariable Long id) {
        if (!businessOutboxService.retryDeadLetter(id)) {
            return AjaxResult.error("死信不存在或已被其他操作处理");
        }
        return AjaxResult.success();
    }
}
