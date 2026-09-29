package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 后台合同中心列表原始数据，展示文案由前端按枚举值统一转换。 */
@Data
public class ContractManageVO {
    private Long id;
    private String contractNo;
    private String contractType;
    private String contractTitle;
    private String contractStatus;
    /** 合同状态中文文案；contractStatus 保留稳定编码供筛选使用。 */
    private String contractStatusText;
    /** 企宗参与方签署进度状态，不替代合同全局状态。 */
    private String signatureProgressStatus;
    private String partyAName;
    private String partyBName;
    private String signerName;
    private String signerPhoneMasked;
    private String bizType;
    private Long bizId;
    private Long companyId;
    private String providerCode;
    private String confirmSource;
    private Long electronicSignChannelConfigId;
    private Integer electronicSignChannelVersion;
    private String providerFlowId;
    private String providerDocumentId;
    private String providerStatus;
    /** 当前待签参与方摘要，供后台列表区分个人与企业签署进度。 */
    private String signProgressText;
    private LocalDateTime providerStatusChangedAt;
    private String archiveStatus;
    private LocalDateTime signedAt;
    private LocalDateTime archivedAt;
}
