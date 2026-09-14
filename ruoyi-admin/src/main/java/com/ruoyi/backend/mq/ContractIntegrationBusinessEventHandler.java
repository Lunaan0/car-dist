package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.backend.service.ContractArchiveService;
import com.ruoyi.backend.service.IDistContractSignRecordService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 合同归档外部 I/O 消费者。
 *
 * <p>合同签署回调只落签署事实并写入 CONTRACT_ARCHIVE_REQUESTED。本消费者再处理远程文件下载、
 * PDF 校验、对象存储归档和摘要计算；归档失败会进入当前消费者自身的重试和死信链路，绝不回滚
 * 已完成的签署状态。</p>
 */
@Component
@RequiredArgsConstructor
public class ContractIntegrationBusinessEventHandler implements BusinessEventHandler {
    private final ContractArchiveService contractArchiveService;
    private final IDistContractSignRecordService contractSignRecordService;
    private final ObjectMapper objectMapper;

    @Override
    public String consumerName() {
        return BusinessEventRouting.CONTRACT_INTEGRATION;
    }

    @Override
    public Set<String> supportedEventTypes() {
        return BusinessEventRouting.eventTypes(consumerName());
    }

    @Override
    public void handle(BusinessEventEnvelope event) {
        if (BusinessEventTypes.TENCENT_ESS_CALLBACK_RECEIVED.equals(event.getEventType())) {
            try {
                if (event.getPayload() == null || event.getPayload().path("callback").isMissingNode()) {
                    throw new ServiceException("腾讯电子签回调事件缺少 callback 正文");
                }
                ElectronicContractCallbackDTO callback = objectMapper.treeToValue(
                    event.getPayload().path("callback"), ElectronicContractCallbackDTO.class);
                contractSignRecordService.applyProviderCallback(callback);
                return;
            } catch (Exception exception) {
                throw new ServiceException("腾讯电子签回调异步处理失败：" + exception.getMessage());
            }
        }
        long contractRecordId = event.getPayload() == null ? 0L : event.getPayload().path("contractRecordId").asLong(0L);
        if (contractRecordId <= 0L) {
            throw new ServiceException("合同归档事件缺少有效的合同记录编号");
        }
        if (!contractArchiveService.processArchiveRequest(contractRecordId)) {
            /*
             * 其他实例仍持有有效归档租约时不消耗失败重试次数。消息会被定向延后，
             * 等待处理方完成或租约过期后再决定是否接管，避免重复下载和重复上传同一合同。
             */
            throw new BusinessEventProcessingException(event.getEventId(), consumerName());
        }
    }
}
