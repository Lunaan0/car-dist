package com.ruoyi.agent.tools;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.agent.model.vo.AgentCarSpecToolResult;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarVariantVo;
import com.ruoyi.backend.service.ICarModelService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 提供给 Agent 的车型参数查询工具。
 */
@Component
public class AgentCarSpecTool {

    private final ICarModelService carModelService;

    public AgentCarSpecTool(ICarModelService carModelService) {
        this.carModelService = carModelService;
    }

    @Tool(description = "查询车型和版本参数。即使用户只提供车型名称、品牌加车型、车型编码，也应先调用本工具确认车型是否存在，并在缺少版本名称时返回可选版本用于澄清。")
    public AgentCarSpecToolResult queryCarSpec(
        @ToolParam(description = "车型名称，例如：问界M7、Model Y") String carModelName,
        @ToolParam(description = "版本名称，例如：智驾 Pro 版、后驱长续航版") String versionName) {

        if (!StringUtils.hasText(carModelName)) {
            return clarification("请先告诉我具体是哪款车，我才能帮您确认车型和配置版本。");
        }

        List<CarModel> matchedModels = findMatchedModels(carModelName.trim());
        if (CollectionUtils.isEmpty(matchedModels)) {
            return clarification("没有找到匹配的车型，请确认车型名称后再试。当前可识别的相近车型有：" + joinModelNames(findModelSuggestions(carModelName.trim())));
        }
        if (matchedModels.size() > 1) {
            return clarification("找到多个近似车型，请补充更完整的车型名称。候选车型：" + joinModelNames(matchedModels));
        }

        CarModel model = matchedModels.get(0);
        CarModelDetailVo detailVo = carModelService.getInfoById(model.getId());
        if (detailVo == null || CollectionUtils.isEmpty(detailVo.getVariantList())) {
            return clarification("该车型暂未配置可查询的版本参数。");
        }
        if (!StringUtils.hasText(versionName)) {
            AgentCarSpecToolResult result = clarification("已找到该车型，请再告诉我具体版本名称，我再为您查询详细参数。");
            result.setCarModelId(model.getId());
            result.setCarModelName(detailVo.getName());
            result.setBrand(detailVo.getBrand());
            result.setAvailableVariantNames(detailVo.getVariantList().stream().map(CarVariantVo::getName).filter(StringUtils::hasText).toList());
            return result;
        }

        List<CarVariantVo> matchedVariants = findMatchedVariants(detailVo.getVariantList(), versionName.trim());
        if (CollectionUtils.isEmpty(matchedVariants)) {
            AgentCarSpecToolResult result = clarification("没有在该车型下找到对应版本，请核对版本名称。");
            result.setCarModelId(model.getId());
            result.setCarModelName(model.getName());
            result.setBrand(model.getBrand());
            result.setAvailableVariantNames(detailVo.getVariantList().stream().map(CarVariantVo::getName).filter(StringUtils::hasText).toList());
            return result;
        }
        if (matchedVariants.size() > 1) {
            AgentCarSpecToolResult result = clarification("该车型下有多个近似版本，请指定更完整的版本名称。");
            result.setCarModelId(model.getId());
            result.setCarModelName(model.getName());
            result.setBrand(model.getBrand());
            result.setAvailableVariantNames(matchedVariants.stream().map(CarVariantVo::getName).toList());
            return result;
        }

        CarVariantVo variant = matchedVariants.get(0);
        AgentCarSpecToolResult result = new AgentCarSpecToolResult();
        result.setSuccess(Boolean.TRUE);
        result.setNeedClarification(Boolean.FALSE);
        result.setMessage("已找到对应车型版本参数，请基于返回字段作答。");
        result.setCarModelId(model.getId());
        result.setCarModelName(detailVo.getName());
        result.setBrand(detailVo.getBrand());
        result.setVariantId(variant.getId());
        result.setVariantName(variant.getName());
        result.setStatusText(detailVo.getStatusText());
        result.setVariantPriceCents(variant.getPriceCents());
        result.setRangeKm(variant.getRangeKm());
        result.setSeats(variant.getSeats());
        result.setDriveType(variant.getDriveType());
        result.setDescription(detailVo.getDescription());
        result.setFeatures(defaultList(variant.getFeatures()));
        result.setAvailableVariantNames(detailVo.getVariantList().stream().map(CarVariantVo::getName).filter(StringUtils::hasText).toList());
        return result;
    }

    private List<CarModel> findMatchedModels(String carModelName) {
        List<CarModel> activeModels = carModelService.list(new LambdaQueryWrapper<CarModel>()
            .eq(CarModel::getIsActive, Boolean.TRUE)
            .orderByAsc(CarModel::getSortOrder)
            .orderByAsc(CarModel::getId));
        String normalizedName = normalize(carModelName);
        List<CarModel> exactMatches = activeModels.stream()
            .filter(model -> buildModelMatchKeys(model).stream().anyMatch(key -> key.equals(normalizedName)))
            .toList();
        if (!CollectionUtils.isEmpty(exactMatches)) {
            return exactMatches;
        }
        return activeModels.stream()
            .filter(model -> buildModelMatchKeys(model).stream()
                .anyMatch(key -> containsEitherDirection(key, normalizedName)))
            .toList();
    }

    /**
     * 车型识别同时兼容编码、车型名以及“品牌+车型名/编码”的自然说法。
     * 例如用户说“星润s8”时，既可能对应 name=星润 S8，也可能是 brand=星润 + code=XRS8。
     */
    private Set<String> buildModelMatchKeys(CarModel model) {
        Set<String> keys = new LinkedHashSet<>();
        addNormalizedKey(keys, model.getName());
        addNormalizedKey(keys, model.getCode());
        addNormalizedKey(keys, joinBrandAndValue(model.getBrand(), model.getName()));
        addNormalizedKey(keys, joinBrandAndValue(model.getBrand(), model.getCode()));
        return keys;
    }

    private void addNormalizedKey(Set<String> keys, String value) {
        String normalized = normalize(value);
        if (StringUtils.hasText(normalized)) {
            keys.add(normalized);
        }
    }

    private String joinBrandAndValue(String brand, String value) {
        if (!StringUtils.hasText(brand)) {
            return value;
        }
        if (!StringUtils.hasText(value)) {
            return brand;
        }
        String trimmedBrand = brand.trim();
        String trimmedValue = value.trim();
        return trimmedValue.startsWith(trimmedBrand) ? trimmedValue : trimmedBrand + trimmedValue;
    }

    private boolean containsEitherDirection(String left, String right) {
        return StringUtils.hasText(left) && StringUtils.hasText(right)
            && (left.contains(right) || right.contains(left));
    }

    private List<CarModel> findModelSuggestions(String carModelName) {
        String normalizedName = normalize(carModelName);
        if (!StringUtils.hasText(normalizedName)) {
            return Collections.emptyList();
        }
        return carModelService.list(new LambdaQueryWrapper<CarModel>()
                .eq(CarModel::getIsActive, Boolean.TRUE)
                .orderByAsc(CarModel::getSortOrder)
                .orderByAsc(CarModel::getId))
            .stream()
            .filter(model -> buildModelMatchKeys(model).stream().anyMatch(key -> sharesMeaningfulToken(key, normalizedName)))
            .limit(5)
            .toList();
    }

    private boolean sharesMeaningfulToken(String modelKey, String userInput) {
        if (!StringUtils.hasText(modelKey) || !StringUtils.hasText(userInput)) {
            return false;
        }
        return longestCommonSubstring(modelKey, userInput) >= 2;
    }

    private int longestCommonSubstring(String left, String right) {
        int[][] dp = new int[left.length() + 1][right.length() + 1];
        int max = 0;
        for (int i = 1; i <= left.length(); i++) {
            for (int j = 1; j <= right.length(); j++) {
                if (left.charAt(i - 1) == right.charAt(j - 1)) {
                    dp[i][j] = dp[i - 1][j - 1] + 1;
                    max = Math.max(max, dp[i][j]);
                }
            }
        }
        return max;
    }

    private List<CarVariantVo> findMatchedVariants(List<CarVariantVo> variants, String versionName) {
        List<CarVariantVo> exactMatches = variants.stream()
            .filter(item -> normalizedEquals(item.getName(), versionName))
            .toList();
        if (!CollectionUtils.isEmpty(exactMatches)) {
            return exactMatches;
        }
        return variants.stream()
            .filter(item -> normalizedContains(item.getName(), versionName) || normalizedContains(versionName, item.getName()))
            .toList();
    }

    private boolean normalizedEquals(String left, String right) {
        return normalize(left).equals(normalize(right));
    }

    private boolean normalizedContains(String text, String keyword) {
        String normalizedText = normalize(text);
        String normalizedKeyword = normalize(keyword);
        return StringUtils.hasText(normalizedText) && StringUtils.hasText(normalizedKeyword) && normalizedText.contains(normalizedKeyword);
    }

    private String normalize(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.replaceAll("[^\\p{IsHan}a-zA-Z0-9]", "")
            .toLowerCase(Locale.ROOT);
    }

    private AgentCarSpecToolResult clarification(String message) {
        AgentCarSpecToolResult result = new AgentCarSpecToolResult();
        result.setSuccess(Boolean.FALSE);
        result.setNeedClarification(Boolean.TRUE);
        result.setMessage(message);
        result.setFeatures(Collections.emptyList());
        result.setAvailableVariantNames(Collections.emptyList());
        return result;
    }

    private List<String> defaultList(List<String> list) {
        return Objects.requireNonNullElse(list, Collections.emptyList());
    }

    private String joinModelNames(List<CarModel> models) {
        if (CollectionUtils.isEmpty(models)) {
            return "暂无可推荐车型";
        }
        return models.stream()
            .map(model -> {
                String displayName = StringUtils.hasText(model.getBrand()) ? model.getBrand() + " " + model.getName() : model.getName();
                return StringUtils.hasText(model.getCode()) ? displayName + "(" + model.getCode() + ")" : displayName;
            })
            .toList()
            .toString();
    }
}
