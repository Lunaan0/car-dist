package com.ruoyi.server.utils;

import com.ruoyi.server.entity.domain.DistContractParticipant;
import com.ruoyi.server.enums.ContractBizType;
import com.ruoyi.server.enums.ContractStatus;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.ContractSignatureProgressStatus;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 合同后台、台账和模拟 PDF 共用的中文业务文案。
 *
 * <p>数据库仍保存稳定编码；这里仅在管理员阅读或生成展示文件时转换，避免文案改动影响签署事实。</p>
 */
public final class ContractDisplayText {
    private static final Map<String, String> CONTRACT_TYPES = Map.of(
        "car_purchase", "购车合同",
        "distributor_authorization", "分销商授权及转介绍奖励合同",
        "marketing_manager", "营销经理协议",
        "store_cooperation", "城市标准门店合作服务协议",
        "area_authorization", "区域授权书",
        "region_operation", "区域运营协议",
        "province_operation", "省级事业合伙人服务协议",
        "city_operation", "市级事业合伙人服务协议",
        "district_operation", "区县级事业合伙人服务协议"
    );
    private static final Map<String, String> CONTRACT_STATUSES = Map.ofEntries(
        Map.entry("unsigned", "未签约"), Map.entry("pending", "待审核"),
        Map.entry("pending_sign", "待签署"), Map.entry("waiting_sign", "待签署"),
        Map.entry("signing", "签署中"), Map.entry("signed", "已签署"),
        Map.entry("completed", "已完成"), Map.entry("rejected", "已拒签"),
        Map.entry("expired", "已过期"), Map.entry("processing", "处理中"),
        Map.entry("cancelled", "已取消")
    );
    private static final Map<String, String> PROVIDERS = Map.of(
        "local_simulation", "本地模拟签署", "qizong", "企宗电子签",
        "offline_proof", "线下签约证明"
    );
    private static final Map<String, String> PROVIDER_STATUSES = Map.ofEntries(
        Map.entry("not_started", "未发起"), Map.entry("creating", "创建中"),
        Map.entry("signing", "签署中"), Map.entry("completed", "已完成"),
        Map.entry("init", "待签署"), Map.entry("part", "签署中"),
        Map.entry("all", "已签署"), Map.entry("willexpire", "即将过期"),
        Map.entry("reject", "已拒签"), Map.entry("cancel", "已撤回"),
        Map.entry("deadline", "已过期"), Map.entry("relieved", "已解除"),
        Map.entry("exception", "流程异常"),
        Map.entry("deposit_refunded", "定金已退回"), Map.entry("qualification_lost", "资格失效"),
        Map.entry("manager_qualification_lost", "营销经理资格失效"),
        Map.entry("store_application_replaced", "门店申请已替换"),
        Map.entry("termination_required", "需人工终止")
    );
    private static final Map<String, String> ARCHIVE_STATUSES = Map.of(
        "waiting_signature", "等待签署", "pending", "待归档", "processing", "归档处理中",
        "ready", "已归档", "failed", "归档失败", "not_required", "无需归档"
    );
    private static final Map<String, String> CONFIRM_SOURCES = Map.of(
        "local_simulation", "本地模拟签署", "qizong_callback", "企宗电子签回调",
        "qizong_reconciliation", "企宗状态查询", "qizong_history_import", "企宗历史合同补录",
        "app_manual_confirm", "历史人工确认", "admin_review", "后台审核"
    );
    private static final Map<String, String> BIZ_TYPES = Map.of(
        "car_order", "购车订单", "dist_user_role", "人员资格", "dist_store", "门店"
    );

    private ContractDisplayText() {
    }

    public static String contractType(ContractType value) {
        return value == null ? "-" : contractType(value.getValue());
    }

    public static String contractType(String value) {
        return text(CONTRACT_TYPES, value, "未知合同类型");
    }

    public static String contractStatus(ContractStatus value) {
        return value == null ? "-" : contractStatus(value.getCode());
    }

    public static String contractStatus(String value) {
        return text(CONTRACT_STATUSES, value, "未知合同状态");
    }

    public static String provider(String value) {
        return text(PROVIDERS, value, "未知签署服务");
    }

    public static String providerStatus(String value) {
        return text(PROVIDER_STATUSES, value, "未知流程状态");
    }

    public static String signatureProgress(ContractSignatureProgressStatus value) {
        if (value == null) return "待核对";
        return switch (value) {
            case WAITING_OWNER -> "待车主签署";
            case WAITING_PARTY_A -> "待甲方签署";
            case PARTIALLY_SIGNED -> "部分签署";
            case COMPLETED -> "签署完成";
            case TERMINAL -> "签署终止";
            case UNKNOWN -> "待核对";
            case CONFLICT -> "状态待核对";
        };
    }

    public static String archiveStatus(String value) {
        return text(ARCHIVE_STATUSES, value, "未知归档状态");
    }

    /** 根据未完成签署方给合同中心提供简明的签署进度文案。 */
    public static String signProgress(String contractStatus, List<DistContractParticipant> participants) {
        return signProgress(contractStatus, null, participants);
    }

    public static String signProgress(String contractStatus, String contractType,
                                      List<DistContractParticipant> participants) {
        if ("signed".equals(contractStatus)) return "签署完成";
        if (!"pending_sign".equals(contractStatus)) return "-";
        List<DistContractParticipant> signers = participants == null ? List.of() : participants;
        if ("car_purchase".equalsIgnoreCase(contractType)) {
            for (DistContractParticipant signer : signers) {
                if (("party_a_company".equalsIgnoreCase(signer.getParticipantRole())
                        || "company".equalsIgnoreCase(signer.getParticipantRole()))
                        && !"signed".equalsIgnoreCase(signer.getSignStatus())) return "待甲方签署";
            }
        }
        for (DistContractParticipant signer : signers) {
            if (!"pending".equalsIgnoreCase(signer.getSignStatus())) continue;
            if ("organization".equalsIgnoreCase(signer.getParticipantType())) return "待企业签署";
            if ("person".equalsIgnoreCase(signer.getParticipantType())) return "待个人签署";
        }
        if (signers.stream().anyMatch(item -> "signing".equalsIgnoreCase(item.getSignStatus()))) return "签署中";
        return "待签署";
    }

    public static String confirmSource(String value) {
        return text(CONFIRM_SOURCES, value, "未知签署来源");
    }

    public static String bizType(ContractBizType value) {
        return value == null ? "待关联" : bizType(value.getValue());
    }

    public static String bizType(String value) {
        return text(BIZ_TYPES, value, "未知业务关联");
    }

    private static String text(Map<String, String> labels, String value, String unknownLabel) {
        if (StringUtils.isBlank(value)) {
            return "-";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return labels.getOrDefault(normalized, unknownLabel);
    }
}
