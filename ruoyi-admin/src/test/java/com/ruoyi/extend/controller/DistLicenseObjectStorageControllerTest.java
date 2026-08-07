package com.ruoyi.extend.controller;

import com.ruoyi.backend.service.ICarOrderLicenseService;
import com.ruoyi.extend.service.ObjectStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistLicenseObjectStorageControllerTest {

    @Mock
    private ObjectStorageService objectStorageService;

    @Mock
    private ICarOrderLicenseService licenseService;

    @InjectMocks
    private DistLicenseObjectStorageController controller;

    @Test
    void previewWritesInlineFileInCurrentRequestAndDeletesTemporaryFile() throws Exception {
        byte[] imageBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        Path temporaryFile = Files.createTempFile("license-preview-test-", ".png");
        Files.write(temporaryFile, imageBytes);
        when(licenseService.getObjectPreviewFile(1L, "license/1/material/test.png"))
            .thenReturn(temporaryFile);
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.preview(1L, "license/1/material/test.png", response);

        assertEquals("image/png", response.getContentType());
        assertEquals("inline", response.getHeader("Content-Disposition"));
        assertArrayEquals(imageBytes, response.getContentAsByteArray());
        assertFalse(Files.exists(temporaryFile));
    }
}
