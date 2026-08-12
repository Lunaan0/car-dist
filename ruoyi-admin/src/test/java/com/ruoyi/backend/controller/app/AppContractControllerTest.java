package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.service.ElectronicSignProvider;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.backend.service.TencentEssCallbackReplayGuard;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppContractControllerTest {

    @Test
    void callbackFailureMustReturnRealHttpErrorAndReleaseClaim() {
        IDistContractSignRecordService contractService = mock(IDistContractSignRecordService.class);
        ElectronicSignProvider provider = mock(ElectronicSignProvider.class);
        TencentEssCallbackReplayGuard replayGuard = mock(TencentEssCallbackReplayGuard.class);
        AppContractController controller = new AppContractController(contractService, provider, replayGuard);
        ElectronicContractCallbackDTO callback = new ElectronicContractCallbackDTO();
        TencentEssCallbackReplayGuard.ReplayClaim claim =
            new TencentEssCallbackReplayGuard.ReplayClaim("lock", "completed", "token");
        when(provider.verifyAndDecodeCallback("body", "signature")).thenReturn(callback);
        when(replayGuard.tryClaim("body")).thenReturn(claim);
        org.mockito.Mockito.doThrow(new ServiceException("archive not ready"))
            .when(contractService).applyProviderCallback(callback);

        var response = controller.tencentEssCallback("body", "signature");

        assertEquals(500, response.getStatusCode().value());
        verify(replayGuard).release(claim);
        verify(replayGuard, never()).complete(claim);
    }

    @Test
    void completedDuplicateCallbackMustReturnSuccessWithoutApplyingAgain() {
        IDistContractSignRecordService contractService = mock(IDistContractSignRecordService.class);
        ElectronicSignProvider provider = mock(ElectronicSignProvider.class);
        TencentEssCallbackReplayGuard replayGuard = mock(TencentEssCallbackReplayGuard.class);
        AppContractController controller = new AppContractController(contractService, provider, replayGuard);
        ElectronicContractCallbackDTO callback = new ElectronicContractCallbackDTO();
        when(provider.verifyAndDecodeCallback("body", "signature")).thenReturn(callback);
        when(replayGuard.tryClaim("body")).thenReturn(null);

        var response = controller.tencentEssCallback("body", "signature");

        assertEquals(200, response.getStatusCode().value());
        verify(contractService, never()).applyProviderCallback(callback);
    }

    @Test
    void signatureValidationFailureMustReturnRealHttpError() {
        IDistContractSignRecordService contractService = mock(IDistContractSignRecordService.class);
        ElectronicSignProvider provider = mock(ElectronicSignProvider.class);
        TencentEssCallbackReplayGuard replayGuard = mock(TencentEssCallbackReplayGuard.class);
        AppContractController controller = new AppContractController(contractService, provider, replayGuard);
        when(provider.verifyAndDecodeCallback("body", "bad-signature"))
            .thenThrow(new ServiceException("signature invalid"));

        var response = controller.tencentEssCallback("body", "bad-signature");

        assertEquals(500, response.getStatusCode().value());
        verify(contractService, never()).applyProviderCallback(org.mockito.ArgumentMatchers.any());
    }
}
