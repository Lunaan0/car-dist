package com.ruoyi.server.entity.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.ContractSignatureProgressStatus;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 统一合同签署记录表
 * </p>
 *
 * @author author
 * @since 2026-07-04
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_contract_sign_record")
public class DistContractSignRecord extends BaseEntity {


    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 合同编号
     */
    private String contractNo;

    /**
     * 合同类型：car_purchase/marketing_manager/store_cooperation/area_authorization/region_operation
     */
    private ContractType contractType;

    /**
     * 合同标题
     */
    private String contractTitle;

    /**
     * 合同状态：pending_sign/signed/cancelled
     */
    private ContractStatus contractStatus;

    /** 独立于合同生效状态的签署进度，特别用于表示企宗 PART 的部分签署事实。 */
    private ContractSignatureProgressStatus signatureProgressStatus;

    /** 签署用户ID(dist_user.id)；历史合同尚未补充本地业务关联时为空。 */
    private Long userId;

    /** 合同创建时冻结的工商主体 ID，避免后续账号换绑影响既有合同。 */
    private Long companyId;

    /** 业务类型：car_order/dist_user_role/dist_store；历史合同业务关联后补时为空。 */
    private ContractBizType bizType;

    /** 业务主键ID；历史合同业务关联后补时为空。 */
    private Long bizId;

    /**
     * 合同文件地址
     */
    private String contractUrl;

    /**
     * 合同模板编码
     */
    private String templateCode;

    /**
     * 合同模板版本
     */
    private String templateVersion;

    /** 创建合同时命中的模板主数据及其映射摘要；历史合同可能为空。 */
    private Long templateId;
    private String templateFingerprint;
    private String templateFieldMappingSnapshot;

    /** 合同创建时冻结的流程配置版本；配置发布后不得改写已发起合同。 */
    private Long flowConfigId;
    private Integer flowConfigVersion;
    private String flowConfigSnapshot;
    private String flowSelectionSnapshot;

    /** 创建合同时冻结的供应商无关模板角色键；模板后续改版时不得影响已发起或已签合同。 */
    private String organizationRoleKey;
    private String personRoleKey;
    /** 双企业模板的乙方企业角色键；旧合同为空时按业务规则回退使用个人角色键。 */
    private String counterpartyOrganizationRoleKey;

    /**
     * 合同正文快照(JSON/HTML/纯文本)
     */
    private String contentSnapshot;

    /**
     * 甲方名称
     */
    private String partyAName;

    /**
     * 乙方名称
     */
    private String partyBName;

    /**
     * 签署人姓名快照
     */
    private String signerName;

    /**
     * 签署人手机号快照
     */
    private String signerPhone;

    /**
     * 签署人身份证号快照
     */
    private String signerIdCardNo;

    /**
     * 首次查看合同时间
     */
    private LocalDateTime viewedAt;

    /**
     * 确认签署完成时间
     */
    private LocalDateTime signedAt;

    /**
     * 确认来源：app_manual_confirm
     */
    private String confirmSource;

    /**
     * 签署渠道：miniapp/simulation/admin；h5 仅可能出现在历史存量数据中。
     */
    private String signChannel;

    /** 电子签供应商及其不可变签署流程标识。 */
    private String providerCode;
    /** 创建合同当时命中的后台电子签渠道配置和版本，启停后不回写历史合同。 */
    private Long electronicSignChannelConfigId;
    private Integer electronicSignChannelVersion;
    /** 仅保存渠道编码、配置编码和版本等非敏感选择快照。 */
    private String electronicSignChannelSnapshot;
    private String providerFlowId;
    /** 企宗电子签创建电子文档后返回的不可变文档编号。 */
    private String providerDocumentId;
    /** 最近一次企宗创建/签署/撤销请求的 RequestId，仅用于问题定位。 */
    private String providerRequestId;
    /** 最近一次已成功处理的企宗 MsgId，便于后台审计且不保存回调明文。 */
    private String providerCallbackMessageId;
    /** 企宗 customerData 的 SHA-256 摘要，只用于回调关联，不保存原始透传值。 */
    private String providerCallbackCustomerDataHash;
    /** 最近一次回调原文摘要，用于幂等审计，不保存回调正文。 */
    private String providerCallbackDigest;
    private String providerStatus;
    /** 企宗流程拒签、超时或异常时保存的最小失败原因，不保存回调原文。 */
    private String providerFailureReason;
    private LocalDateTime providerStatusChangedAt;

    /** 已签合同和证据归档信息；业务合同仅在归档完成后生效。 */
    private String evidenceUrl;
    private LocalDateTime archivedAt;

    /** 私有对象存储中的稳定归档位置；接口只动态返回短时预签名地址。 */
    private String archiveBucket;
    private String archiveObjectKey;
    private String archiveFileName;
    private String archiveFileSha256;
    /** waiting_signature/pending/processing/ready/failed/not_required。 */
    private String archiveStatus;
    /** 本地模拟合同 PDF 模板版本；企宗归档文件不依赖本字段。 */
    private String archiveRenderVersion;
    private Integer archiveRetryCount;
    private LocalDateTime archiveNextRetryAt;
    /** 归档处理权令牌，避免过期实例覆盖后来接管实例的归档结果。 */
    private String archiveClaimToken;
    private LocalDateTime archiveClaimUntil;
    private String archiveError;

    /** 本合同快照选定的企宗电子签企业主体和印章。 */
    private String companyTenantId;
    private String sealId;

    /** 双企业合同甲乙双方快照；旧合同继续使用 companyId/companyTenantId/sealId。 */
    private Long partyACompanyId;
    private Long partyBCompanyId;
    private String partyACompanyTenantId;
    private String partyASealId;
    private String partyBCompanyTenantId;
    private String partyBSealId;

}
