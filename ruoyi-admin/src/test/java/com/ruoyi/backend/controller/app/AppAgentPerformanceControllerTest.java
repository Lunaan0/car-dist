package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.AgentPerformanceExportVO;
import com.ruoyi.backend.service.AppAgentService;
import com.ruoyi.backend.utils.AppSecurityUtils;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppAgentPerformanceControllerTest {

    @Test
    void shouldExportCurrentPeriodAsExcelAttachment() throws Exception {
        AppAgentService service = mock(AppAgentService.class);
        AppAgentController controller = new AppAgentController(service);
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(service.performanceExportRows(8L, "quarter", null, null)).thenReturn(List.of(
            new AgentPerformanceExportVO("汇总", "辖区订单", "2026-07-01", "2026-08-11",
                "", "", "38", "单")));

        try (MockedStatic<AppSecurityUtils> security = mockStatic(AppSecurityUtils.class)) {
            security.when(AppSecurityUtils::getRequiredDistUserId).thenReturn(8L);

            controller.performanceExport(response, "quarter", null, null);
        }

        assertTrue(response.getContentType()
            .startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        assertTrue(response.getHeader("Content-Disposition").endsWith(".xlsx"));
        assertTrue(response.getContentAsByteArray().length > 0);
        try (XSSFWorkbook workbook = new XSSFWorkbook(
            new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("个人业绩", workbook.getSheetAt(0).getSheetName());
            assertEquals("辖区订单", workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
            assertEquals("38", workbook.getSheetAt(0).getRow(1).getCell(6).getStringCellValue());
        }
        verify(service).performanceExportRows(8L, "quarter", null, null);
    }

    @Test
    void shouldForwardPeriodAndLegacyDateRangeToService() {
        AppAgentService service = mock(AppAgentService.class);
        AppAgentController controller = new AppAgentController(service);
        LocalDate start = LocalDate.of(2026, 8, 1);
        LocalDate end = LocalDate.of(2026, 8, 11);

        try (MockedStatic<AppSecurityUtils> security = mockStatic(AppSecurityUtils.class)) {
            security.when(AppSecurityUtils::getRequiredDistUserId).thenReturn(8L);

            controller.performance("month", start, end);
        }

        verify(service).performance(8L, "month", start, end);
    }
}
