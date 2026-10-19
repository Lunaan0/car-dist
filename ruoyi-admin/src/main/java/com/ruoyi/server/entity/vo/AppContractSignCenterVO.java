package com.ruoyi.server.entity.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "App 合同签约中心")
public class AppContractSignCenterVO {

    @Schema(description = "待签署数量", example = "2")
    private Integer pendingCount;

    @Schema(description = "已签署数量", example = "1")
    private Integer signedCount;

    @Schema(description = "合同卡片列表")
    private List<ContractCardVO> contractList;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "合同卡片")
    public static class ContractCardVO {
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

        @Schema(description = "业务类型", example = "dist_user_role")
        private String bizType;

        @Schema(description = "业务ID", example = "8")
        private Long bizId;

        @Schema(description = "是否为当前推广资格对应的授权合同")
        private Boolean qualificationContract;

        @Schema(description = "甲方名称")
        private String partyAName;

        @Schema(description = "乙方名称")
        private String partyBName;

        @Schema(description = "签署时间")
        private LocalDateTime signedAt;

        @Schema(description = "签署时间文案", example = "2026-07-04 10:20:30")
        private String signedAtText;

        @Schema(description = "按钮文案", example = "去签署")
        private String actionText;

        @Schema(description = "按钮是否可点击", example = "true")
        private Boolean actionEnabled;

        private String providerCode;
        private String providerName;
        private Integer channelVersion;
        private String providerStatus;
        private String archiveStatus;
    }
}
