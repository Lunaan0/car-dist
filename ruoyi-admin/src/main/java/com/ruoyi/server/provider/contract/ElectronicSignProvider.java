package com.ruoyi.server.provider.contract;

import com.ruoyi.server.entity.vo.ElectronicSignTemplateVO;

import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;

import java.util.List;

/** 供应商无关的电子签提供方边界，合同编排不依赖具体厂商 SDK。 */
public interface ElectronicSignProvider {
    String providerCode();
    /** 查询并校验供应商模板的可用状态，供合同模板映射和发起前检查复用。 */
    default ElectronicSignTemplateVO describeTemplates(DistCompany company, String templateId) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持模板查询");
    }
    String createAndStartFlow(DistContractSignRecord record, List<DistContractParticipant> participants);
    /** 供应商存在独立文档准备阶段时才需要覆盖；模板发起型供应商可直接返回。 */
    default void startFlow(DistContractSignRecord record) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持异步启动流程");
    }
    /**
     * 为原生 App 获取供应商小程序跳转路径。当前产品不提供 H5 签署入口。
     */
    default String createMiniProgramPath(DistContractSignRecord record, DistContractParticipant participant) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持小程序签署");
    }
    /** 按需生成纯只读合同预览链接；该链接不得持久化或写入日志。 */
    default String createReadOnlyPreviewUrl(DistContractSignRecord record, DistContractParticipant participant) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持合同预览");
    }
    /**
     * 撤销尚未有人工参与方完成签署的流程。实现必须先在供应商侧撤销成功，再允许本地
     * 将合同标记为取消，避免本地与供应商合同中心出现相互矛盾的状态。
     */
    default void cancelFlow(DistContractSignRecord record) {
        throw new com.ruoyi.common.exception.ServiceException("当前签署服务不支持后台撤销流程");
    }
    ElectronicContractCallbackDTO verifyAndDecodeCallback(String rawBody, String contentSignature);
    String getCompletedContractUrl(DistContractSignRecord record);
}
