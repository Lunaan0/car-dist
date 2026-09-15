package com.ruoyi.backend.entity.vo;

import com.ruoyi.common.annotation.Sensitive;
import com.ruoyi.common.enums.DesensitizedType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 合同详情")
public class AppContractDetailVO {

    @Schema(description = "记录ID", example = "1")
    private Long id;

    @Schema(description = "合同编号", example = "LC202607040001")
    private String contractNo;

    @Schema(description = "合同类型", example = "marketing_manager")
    private String contractType;

    @Schema(description = "合同类型文案", example = "门店合作协议")
    private String contractTypeText;

    @Schema(description = "合同标题", example = "门店合作协议")
    private String contractTitle;

    @Schema(description = "合同状态", example = "pending_sign")
    private String contractStatus;

    @Schema(description = "合同状态文案", example = "待签署")
    private String contractStatusText;

    @Schema(description = "合同文件地址")
    private String contractUrl;

    @Schema(description = "合同模板编码")
    private String templateCode;

    @Schema(description = "合同模板版本")
    private String templateVersion;

    @Schema(description = "合同正文快照")
    private String contentSnapshot;

    @Schema(description = "甲方名称")
    private String partyAName;

    @Schema(description = "乙方名称")
    private String partyBName;

    @Schema(description = "签署人姓名")
    private String signerName;

    @Schema(description = "签署人手机号")
    @Sensitive(desensitizedType = DesensitizedType.PHONE)
    private String signerPhone;

    @Schema(description = "签署人身份证号")
    @Sensitive(desensitizedType = DesensitizedType.ID_CARD)
    private String signerIdCardNo;

    @Schema(description = "业务类型", example = "dist_user_role")
    private String bizType;

    @Schema(description = "业务ID", example = "8")
    private Long bizId;

    @Schema(description = "首次查看时间")
    private LocalDateTime viewedAt;

    @Schema(description = "首次查看时间文案", example = "2026-07-04 10:20:30")
    private String viewedAtText;

    @Schema(description = "签署完成时间")
    private LocalDateTime signedAt;

    @Schema(description = "签署完成时间文案", example = "2026-07-04 10:30:12")
    private String signedAtText;

    @Schema(description = "确认来源", example = "app_manual_confirm")
    private String confirmSource;

    @Schema(description = "签署渠道", example = "miniapp")
    private String signChannel;

    @Schema(description = "按钮文案", example = "前往签署")
    private String actionText;

    @Schema(description = "按钮是否可点击", example = "true")
    private Boolean actionEnabled;

    /** 电子签供应商侧流程和归档结果原始字段。 */
    private String providerCode;
    private String providerName;
    private Integer channelVersion;
    private String providerFlowId;
    private String providerStatus;
    private String evidenceUrl;
    private LocalDateTime archivedAt;
}
