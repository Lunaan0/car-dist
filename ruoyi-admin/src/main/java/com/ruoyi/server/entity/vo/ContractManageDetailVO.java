package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 后台合同详情，保留合同冻结证据和归档状态而不暴露预签名地址。 */
@Data
public class ContractManageDetailVO extends ContractManageVO {
    private String templateCode;
    private String templateVersion;
    private String electronicSignChannelSnapshot;
    private String providerRequestId;
    private String providerCallbackMessageId;
    /** 已转换为中文表单/表格的冻结业务快照，管理端不再返回原始 JSON。 */
    private ContractSnapshotViewVO snapshot;
    private String signerIdCardMasked;
    private String archiveFileName;
    private String archiveFileSha256;
    private String archiveRenderVersion;
    private Integer archiveRetryCount;
    private LocalDateTime archiveNextRetryAt;
    private String archiveError;
    private List<ContractParticipantManageVO> participants;
    private Boolean templateSnapshotComplete;
    private Boolean subjectSnapshotComplete;
    private Boolean signingAllowed;
    private String blockingReason;
    private String suggestedAction;
}
