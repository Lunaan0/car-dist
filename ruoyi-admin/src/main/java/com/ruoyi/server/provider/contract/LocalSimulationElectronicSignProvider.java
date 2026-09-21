package com.ruoyi.server.provider.contract;

import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;
import com.ruoyi.server.provider.contract.ElectronicSignProvider;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 本地模拟提供方仅标识测试合同来源。
 *
 * <p>模拟签署的用户归属、参与方校验和业务回写仍由合同编排服务统一负责，避免模拟实现成为
 * 绕过正式签署前置校验的独立入口。</p>
 */
@Service
public class LocalSimulationElectronicSignProvider implements ElectronicSignProvider {
    public static final String CODE = "local_simulation";

    @Override
    public String providerCode() {
        return CODE;
    }

    @Override
    public String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants) {
        return "simulation-" + record.getId();
    }

    @Override
    public void startFlow(DistContractSignRecord record) {
        // 本地模拟不存在远端文档合成阶段。
    }

    @Override
    public String createSignUrl(DistContractSignRecord record, DistContractParticipant participant) {
        return null;
    }

    @Override
    public void cancelFlow(DistContractSignRecord record) {
        // 本地模拟没有远端流程；合同编排服务仍会使用条件更新保证不会取消已生效合同。
    }

    @Override
    public ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String contentSignature) {
        throw new ServiceException("本地模拟签署不接收供应商回调");
    }

    @Override
    public String getCompletedContractUrl(DistContractSignRecord record) {
        return null;
    }
}
