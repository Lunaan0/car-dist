package com.ruoyi.server.entity.vo;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

import java.time.LocalDateTime;

/** 合同台账导出行，管理员阅读列使用中文文案，原始编码继续保留在合同事实表。 */
@Data
public class ContractManageExportVO {
    @Excel(name = "合同编号")
    private String contractNo;
    @Excel(name = "合同类型")
    private String contractType;
    @Excel(name = "合同标题")
    private String contractTitle;
    @Excel(name = "合同状态")
    private String contractStatus;
    @Excel(name = "签署进度")
    private String signatureProgressStatus;
    @Excel(name = "甲方")
    private String partyAName;
    @Excel(name = "乙方")
    private String partyBName;
    @Excel(name = "签署人")
    private String signerName;
    @Excel(name = "业务类型")
    private String bizType;
    @Excel(name = "业务编号")
    private Long bizId;
    @Excel(name = "签署提供方")
    private String providerCode;
    @Excel(name = "签署流程状态")
    private String providerStatus;
    @Excel(name = "归档状态")
    private String archiveStatus;
    @Excel(name = "签署来源")
    private String confirmSource;
    @Excel(name = "签署时间", dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signedAt;
    @Excel(name = "归档时间", dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime archivedAt;
}
