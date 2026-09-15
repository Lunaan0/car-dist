package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistContractParticipant;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;

import java.util.List;

/** 提供方边界接口，使合同编排与腾讯 SDK 细节解耦。 */
public interface ElectronicSignProvider {
    String providerCode();
    String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants);
    /** 文档异步合成成功后才允许启动流程，避免复杂模板以半成品进入签署。 */
    default void startFlow(DistContractSignRecord record) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持异步启动流程");
    }
    String createSignUrl(DistContractSignRecord record, DistContractParticipant participant);
    /**
     * 撤销尚未有人工参与方完成签署的流程。实现必须先在供应商侧撤销成功，再允许本地
     * 将合同标记为取消，避免本地与腾讯合同中心出现相互矛盾的状态。
     */
    default void cancelFlow(DistContractSignRecord record) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持后台撤销流程");
    }
    ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String contentSignature);
    String getCompletedContractUrl(DistContractSignRecord record);
}
