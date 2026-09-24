package com.ruoyi.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.vo.ContractSnapshotFieldVO;
import com.ruoyi.server.entity.vo.ContractSnapshotSectionVO;
import com.ruoyi.server.entity.vo.ContractSnapshotViewVO;
import com.ruoyi.server.enums.ContractType;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 将合同创建时冻结的 JSON 快照转换为管理员可阅读的中文表单和表格。
 *
 * <p>该服务只读取合同记录中的快照，不回查订单、门店或用户实时资料；因此 PDF、后台详情和
 * 后续导出始终呈现同一份历史事实。</p>
 */
@Service
@RequiredArgsConstructor
public class ContractSnapshotPresentationService {
    private static final Map<String, String> PAYMENT_MODES = Map.of("full", "全款", "loan", "贷款");
    private static final Map<String, String> ORGANIZATION_LEVELS = Map.of(
        "province", "省级", "city", "市级", "district", "区县级");
    private static final Map<String, String> QUOTE_RULES = Map.of("new_car_v1", "新车规则（v1）");
    private static final Map<String, String> SEAT_COVERAGES = Map.of("per_seat_10_thousand", "每座 1 万元");

    private final ObjectMapper objectMapper;

    public ContractSnapshotViewVO present(DistContractSignRecord record) {
        ContractSnapshotViewVO result = new ContractSnapshotViewVO();
        if (record == null || StringUtils.isBlank(record.getContentSnapshot())) {
            result.setParseStatus("empty");
            result.setMessage("该合同未保存可展示的冻结业务快照。");
            return result;
        }
        try {
            JsonNode root = objectMapper.readTree(record.getContentSnapshot());
            if (root == null || !root.isObject()) {
                return invalid(result);
            }
            ContractType type = record.getContractType();
            if (type == null) {
                addGenericSection(result, root);
            } else {
                switch (type) {
                    case CAR_PURCHASE -> addPurchaseSections(result, root);
                    case DISTRIBUTOR_AUTHORIZATION -> addDistributorAuthorizationSections(result, root);
                    case MARKETING_MANAGER -> addMarketingManagerSections(result, root);
                    case STORE_COOPERATION -> addStoreCooperationSections(result, root);
                    case AREA_AUTHORIZATION -> addAreaAuthorizationSections(result, root);
                    case REGION_OPERATION, PROVINCE_OPERATION, CITY_OPERATION, DISTRICT_OPERATION -> addRegionOperationSections(result, root);
                }
            }
            if (result.getSections().isEmpty()) {
                return invalid(result);
            }
            result.setParseStatus("normal");
            return result;
        } catch (Exception exception) {
            return invalid(result);
        }
    }

    private ContractSnapshotViewVO invalid(ContractSnapshotViewVO result) {
        result.setParseStatus("invalid");
        result.setMessage("冻结快照格式异常，暂无法结构化展示，请联系管理员核查合同归档。");
        result.getSections().clear();
        return result;
    }

    private void addPurchaseSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("订单与签约方",
            field("订单编号", text(root, "orderNo")), field("订单 ID", text(root, "orderId")),
            field("签约主体", text(root, "partyAName")), field("购车人", text(root, "buyerName")),
            field("门店编号", text(root, "storeId")), field("购车人编号", text(root, "buyerUserId"))));
        result.getSections().add(descriptions("车辆信息",
            field("车辆品牌型号", text(root, "vehicleBrandModel")), field("车辆车型", text(root, "vehicleModelName")),
            field("配置版本", text(root, "vehicleVariantName")), field("车身颜色", text(root, "vehicleColor"))));
        result.getSections().add(descriptions("购车与付款",
            field("购车方式", label(PAYMENT_MODES, text(root, "purchaseMode"), "未选择")),
            field("合同总金额", cents(root, "totalAmountCents")), field("车辆价格", cents(root, "vehiclePriceCents")),
            field("购置税", cents(root, "purchaseTaxCents")), field("保险费用", cents(root, "insuranceCents")),
            field("上牌服务费", cents(root, "licenseServiceFeeCents")), field("定金", cents(root, "depositAmountCents")),
            field("落地总价大写", text(root, "totalAmountUppercase")), field("裸车价大写", text(root, "vehiclePriceUppercase")),
            field("客户服务费", cents(root, "customerServiceFeeCents")), field("GPS费", cents(root, "gpsFeeCents")),
            field("其他综合杂费", cents(root, "otherFeeCents")),
            field("首付款", cents(root, "upfrontPaymentCents")), field("车辆首付款", cents(root, "vehicleDownPaymentCents")),
            field("费用口径", text(root, "feeAmountNature"))));
        result.getSections().add(descriptions("贷款信息",
            field("贷款本金", cents(root, "financedPrincipalCents")), field("贷款年限", years(root, "loanYears")),
            field("是否选择贷款", yesNo(root, "loanSelected")), field("是否选择全款", yesNo(root, "fullPaymentSelected")),
            field("计价规则", label(QUOTE_RULES, text(root, "quoteRuleVersion"), "未记录"))));
        result.getSections().add(descriptions("分销资格",
            field("分销授权合同", "购车合同签署后另行发起"),
            field("权益生效条件", "购车合同与分销授权合同均完成签署")));
        addInsuranceSections(result, root.path("insurancePlanSnapshot"));
    }

    private void addDistributorAuthorizationSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("购车与签约方",
            field("订单编号", text(root, "orderNo")), field("订单 ID", text(root, "orderId")),
            field("甲方", text(root, "partyAName")), field("乙方", text(root, "buyerName"))));
        result.getSections().add(descriptions("分销权益",
            field("授权内容", "推广卖车及转介绍奖励"),
            field("生效条件", "本合同完成签署，且关联购车合同已完成签署"),
            field("购车方式", label(PAYMENT_MODES, text(root, "purchaseMode"), "未记录"))));
    }

    private void addInsuranceSections(ContractSnapshotViewVO result, JsonNode rawPlan) {
        JsonNode plan = parseEmbeddedJson(rawPlan);
        if (plan == null || !plan.isObject()) {
            result.getSections().add(descriptions("保险方案", field("保险方案", "未选择或未保存保险方案")));
            return;
        }
        JsonNode product = plan.path("insuranceProduct");
        result.getSections().add(descriptions("保险方案",
            field("保险类型", text(plan, "insuranceType")), field("保险名称", text(product, "insuranceName")),
            field("产品名称", text(product, "productName")), field("座位保障", label(SEAT_COVERAGES, text(plan, "seatCoverage"), "未记录")),
            field("计价规则", label(QUOTE_RULES, text(plan, "ruleVersion"), "未记录")),
            field("保障说明", text(plan, "coverageContent"))));
        JsonNode items = product.path("coverageItems");
        if (items.isArray() && !items.isEmpty()) {
            ContractSnapshotSectionVO section = table("保障项目", List.of("保障项目", "保障说明", "默认选择", "保费"));
            for (JsonNode item : items) {
                section.getTableRows().add(List.of(
                    text(item, "itemName"), text(item, "description"), yesNo(item, "basicDefault"), cents(item, "premiumCents")));
            }
            result.getSections().add(section);
        }
    }

    private void addMarketingManagerSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("申请人与签约主体",
            field("申请人", text(root, "applicantName")), field("申请人编号", text(root, "applicantUserId")),
            field("推广码", text(root, "promotionCode")), field("签约公司", text(root, "companyName")),
            field("统一社会信用代码", text(root, "unifiedSocialCreditCode")), field("注册地址", text(root, "registeredAddress"))));
        result.getSections().add(descriptions("门店与达标条件",
            field("所属门店", text(root, "storeName")), field("门店地址", text(root, "storeLocation")),
            field("已完成有效订单", text(root, "qualifiedOrderCount")), field("申请门槛", text(root, "targetOrderCount") + " 张有效订单")));
        result.getSections().add(descriptions("合作期限与奖励",
            field("合作期限", text(root, "termMonths") + " 个月"), field("每月有效订单目标", text(root, "monthlyValidOrderTarget") + " 笔"),
            field("管理奖励", cents(root, "managerRewardCents"))));
        result.getSections().add(descriptions("业务规则",
            field("有效订单规则", text(root, "validOrderRule")), field("普通成员层级", text(root, "ordinaryMemberDepth")),
            field("同级营销经理规则", text(root, "peerManagerRule"))));
        addClauses(result, root.path("clauses"));
    }

    private void addClauses(ContractSnapshotViewVO result, JsonNode clauses) {
        if (!clauses.isArray() || clauses.isEmpty()) {
            return;
        }
        ContractSnapshotSectionVO section = table("协议条款", List.of("条款", "内容"));
        for (JsonNode clause : clauses) {
            section.getTableRows().add(List.of(text(clause, "title"), text(clause, "content")));
        }
        result.getSections().add(section);
    }

    private void addStoreCooperationSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("门店资料",
            field("门店名称", text(root, "storeName")), field("门店编号", text(root, "storeId")), field("门店地址", text(root, "location"))));
        result.getSections().add(descriptions("推荐关系", field("推荐人编号", text(root, "referrerUserId"))));
    }

    private void addAreaAuthorizationSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("区域资格与考核条件",
            field("资格编号", text(root, "qualificationId")), field("申请代理编号", text(root, "agentUserId")),
            field("授权省份", text(root, "provinceName")), field("当前有效门店数", text(root, "effectiveStoreCount")),
            field("达标门店数", text(root, "thresholdStoreCount")), field("是否自动降级", yesNo(root, "noAutomaticDowngrade"))));
    }

    private void addRegionOperationSections(ContractSnapshotViewVO result, JsonNode root) {
        result.getSections().add(descriptions("签约主体",
            field("代理公司", text(root, "companyName")), field("代理公司编号", text(root, "companyId")),
            field("集团公司编号", text(root, "groupCompanyId")), field("代理账号编号", text(root, "agentUserId"))));
        result.getSections().add(descriptions("代理层级", field("代理级别", label(ORGANIZATION_LEVELS, text(root, "organizationLevel"), "未记录"))));
        result.getSections().add(descriptions("区域范围",
            field("省份", text(root, "provinceName")), field("城市", text(root, "cityName")), field("区县", text(root, "districtName"))));
    }

    private void addGenericSection(ContractSnapshotViewVO result, JsonNode root) {
        List<ContractSnapshotFieldVO> fields = new ArrayList<>();
        root.fields().forEachRemaining(entry -> {
            if (entry.getValue().isValueNode()) {
                fields.add(field("其他冻结信息", display(entry.getValue())));
            }
        });
        if (!fields.isEmpty()) {
            result.getSections().add(descriptions("其他冻结信息", fields));
        }
    }

    private ContractSnapshotSectionVO descriptions(String title, ContractSnapshotFieldVO... fields) {
        return descriptions(title, List.of(fields));
    }

    private ContractSnapshotSectionVO descriptions(String title, List<ContractSnapshotFieldVO> fields) {
        ContractSnapshotSectionVO section = new ContractSnapshotSectionVO();
        section.setTitle(title);
        section.setLayout("descriptions");
        section.setFields(fields);
        return section;
    }

    private ContractSnapshotSectionVO table(String title, List<String> headers) {
        ContractSnapshotSectionVO section = new ContractSnapshotSectionVO();
        section.setTitle(title);
        section.setLayout("table");
        section.setTableHeaders(headers);
        return section;
    }

    private ContractSnapshotFieldVO field(String label, String value) {
        return new ContractSnapshotFieldVO(label, StringUtils.defaultIfBlank(value, "-"));
    }

    private JsonNode parseEmbeddedJson(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        try {
            return node.isTextual() ? objectMapper.readTree(node.asText()) : node;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.path(field).isMissingNode() || node.path(field).isNull()) {
            return "-";
        }
        return display(node.path(field));
    }

    private String display(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode() || StringUtils.isBlank(node.asText()) ? "-" : node.asText();
    }

    private String yesNo(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.path(field);
        if (value == null || value.isMissingNode() || value.isNull()) {
            return "-";
        }
        return value.asBoolean() ? "是" : "否";
    }

    private String cents(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.path(field);
        if (value == null || !value.canConvertToLong()) {
            return "-";
        }
        NumberFormat format = NumberFormat.getNumberInstance(Locale.CHINA);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return "¥" + format.format(BigDecimal.valueOf(value.asLong(), 2));
    }

    private String years(JsonNode node, String field) {
        String value = text(node, field);
        return "-".equals(value) ? "-" : value + " 年";
    }

    private String label(Map<String, String> labels, String value, String blankLabel) {
        if (StringUtils.isBlank(value) || "-".equals(value)) {
            return blankLabel;
        }
        return labels.getOrDefault(value.trim().toLowerCase(Locale.ROOT), "未识别");
    }
}
