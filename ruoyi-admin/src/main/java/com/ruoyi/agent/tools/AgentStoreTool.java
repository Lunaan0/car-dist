package com.ruoyi.agent.tools;

import com.ruoyi.agent.model.vo.AgentStoreInfo;
import com.ruoyi.agent.model.vo.AgentStoreQueryResult;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.service.IDistStoreService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 向 Agent 提供全国售车门店的只读查询能力。
 *
 * <p>售车门店口径固定为状态正常的门店。合同状态属于合作流程字段，历史门店数据未补齐该字段时不能据此误判门店不存在。</p>
 */
@Component
public class AgentStoreTool {

    private static final int OVERVIEW_SAMPLE_SIZE = 5;
    private static final int LOCATION_RESULT_SIZE = 10;

    private final IDistStoreService distStoreService;

    public AgentStoreTool(IDistStoreService distStoreService) {
        this.distStoreService = distStoreService;
    }

    /** 查询全国售车门店总数，并返回少量门店名称和地址示例。 */
    @Tool(description = "查询当前全国状态正常的售车门店总数，并列出最多 5 个门店名称和地址示例。"
        + "用户询问全国有多少家售车门店、有哪些门店时必须调用此工具；不得自行猜测门店数量。")
    public AgentStoreQueryResult queryNationalSalesStoreOverview() {
        List<DistStore> stores = distStoreService.listNationalSalesStores();
        List<AgentStoreInfo> samples = stores.stream()
            .sorted(Comparator.comparing(DistStore::getId, Comparator.nullsLast(Long::compareTo)))
            .limit(OVERVIEW_SAMPLE_SIZE)
            .map(this::toStoreInfo)
            .toList();
        return new AgentStoreQueryResult(true, !stores.isEmpty(), stores.size(),
            stores.isEmpty() ? "当前系统未查询到正常营业的售车门店。"
                : "已查询到全国售车门店总数，示例门店仅用于概览。",
            samples);
    }

    /** 根据城市、区县、地址片段或门店名称查询售车门店，并返回实际门店地址。 */
    @Tool(description = "根据用户提供的城市、区县、地址片段或门店名称，准确查询当地是否存在正常营业的售车门店。"
        + "查询结果会返回门店名称和地址。用户问某地有没有店、店在哪里时必须调用此工具；不要根据常识猜测。")
    public AgentStoreQueryResult querySalesStoresByLocation(
        @ToolParam(description = "用户提到的城市、区县、地址片段或门店名称，例如：南昌、红谷滩、星润汽车南昌旗舰店") String locationKeyword) {

        if (!StringUtils.hasText(locationKeyword)) {
            return new AgentStoreQueryResult(false, false, 0, "缺少需要查询的城市、区域或门店名称。", List.of());
        }
        String keyword = extractLocationKeyword(locationKeyword);
        if (!StringUtils.hasText(keyword)) {
            return new AgentStoreQueryResult(false, false, 0, "未能识别需要查询的城市、区域或门店名称。", List.of());
        }
        List<DistStore> matchedStores = distStoreService.listNationalSalesStores().stream()
            .filter(store -> containsNormalized(store.getStoreName(), keyword)
                || containsNormalized(store.getLocation(), keyword))
            .sorted(Comparator.comparing(DistStore::getId, Comparator.nullsLast(Long::compareTo)))
            .toList();
        List<AgentStoreInfo> results = matchedStores.stream()
            .limit(LOCATION_RESULT_SIZE)
            .map(this::toStoreInfo)
            .toList();
        return new AgentStoreQueryResult(true, !matchedStores.isEmpty(), matchedStores.size(),
            matchedStores.isEmpty() ? "当前系统未查询到该地区正常营业的售车门店。"
                : "已查询到匹配的售车门店，请仅依据返回的名称和地址回答。",
            results);
    }

    private AgentStoreInfo toStoreInfo(DistStore store) {
        return new AgentStoreInfo(store.getId(), store.getStoreName(), store.getLocation());
    }

    private boolean containsNormalized(String text, String keyword) {
        return StringUtils.hasText(keyword) && normalize(text).contains(keyword);
    }

    private String normalize(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.replaceAll("[^\\p{IsHan}a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
    }

    /**
     * 兼容模型将用户完整问句直接传入工具的情况。
     * 例如“南昌附近有没有门店”会提取为“南昌”，避免问句词干扰地址匹配。
     */
    private String extractLocationKeyword(String input) {
        String keyword = normalize(input);
        String[] fillerWords = {"我想问一下", "请问一下", "请问", "有没有", "是否存在", "有无", "附近", "哪里", "在哪", "门店", "店面", "售车", "销售", "店铺", "店"};
        for (String fillerWord : fillerWords) {
            keyword = keyword.replace(normalize(fillerWord), "");
        }
        return keyword;
    }
}
