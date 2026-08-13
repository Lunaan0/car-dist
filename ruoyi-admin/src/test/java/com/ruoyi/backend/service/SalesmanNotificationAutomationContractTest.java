package com.ruoyi.backend.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 自动通知链路的源码契约测试，防止业务触发点在后续重构中被静默移除。 */
class SalesmanNotificationAutomationContractTest {

    private static final Path PROJECT_ROOT = Path.of("..").toAbsolutePath().normalize();

    @Test
    void businessEventsAndScheduledJobsShouldDispatchSalesmanNotifications() throws Exception {
        String notificationService = read("ruoyi-admin/src/main/java/com/ruoyi/backend/service/"
            + "SalesmanBusinessNotificationService.java");
        String performanceTask = read("ruoyi-admin/src/main/java/com/ruoyi/backend/task/"
            + "SalesmanPerformanceNotificationTask.java");
        String noticeController = read("ruoyi-admin/src/main/java/com/ruoyi/web/controller/system/"
            + "SysNoticeController.java");
        String messageService = read("ruoyi-admin/src/main/java/com/ruoyi/backend/service/"
            + "DistMessageNotifyService.java");

        assertTrue(notificationService.contains("TransactionSynchronizationManager.registerSynchronization"));
        assertTrue(notificationService.contains("notifyPerformanceGenerated"));
        assertTrue(notificationService.contains("notifySystemAnnouncement"));
        assertTrue(performanceTask.contains("@Scheduled"));
        assertTrue(performanceTask.contains("getBusinessData"));
        assertTrue(noticeController.contains("notifySystemAnnouncement"));
        assertTrue(noticeController.contains("taskExecutor.execute"));
        assertTrue(messageService.contains("return \"system\";"));
    }

    private String read(String relativePath) throws Exception {
        return Files.readString(PROJECT_ROOT.resolve(relativePath), StandardCharsets.UTF_8);
    }
}
