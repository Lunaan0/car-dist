package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;

import java.util.List;

/** 提供方边界接口，使合同编排与腾讯 SDK 细节解耦。 */
public interface ElectronicSignProvider {
    String providerCode();
    String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants);
    String createSignUrl(DistContractSignRecord record, DistContractParticipant participant);
    ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String contentSignature);
    String getCompletedContractUrl(DistContractSignRecord record);
}
