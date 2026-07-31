package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.ruoyi.backend.entity.domain.DistMaintenanceService;
import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.enums.ServiceTechnicianSkill;
import com.ruoyi.backend.mapper.DistMaintenanceOrderItemMapper;
import com.ruoyi.backend.mapper.DistMaintenanceOrderMapper;
import com.ruoyi.backend.mapper.DistMaintenanceServiceMapper;
import com.ruoyi.backend.mapper.DistRescueOrderMapper;
import com.ruoyi.backend.mapper.DistRescueServiceMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 将具体订单解析为必须审核通过的技能集合。
 *
 * <p>服务项目管理页维护 requiredSkillCodes；这里不依赖服务名称匹配，防止运营改名后造成错误派单。
 * 配件配送和到店安装没有特定技能要求，返回空集合但仍由调用方校验技师账号、审核和接单状态。</p>
 */
@Service
@RequiredArgsConstructor
public class TechnicianOrderEligibilityService {
    public static final String ORDER_RESCUE = "RESCUE";
    public static final String ORDER_MAINTENANCE = "MAINTENANCE";
    public static final String ORDER_ACCESSORY = "ACCESSORY";

    private final DistRescueOrderMapper rescueOrderMapper;
    private final DistMaintenanceOrderMapper maintenanceOrderMapper;
    private final DistMaintenanceOrderItemMapper maintenanceOrderItemMapper;
    private final DistRescueServiceMapper rescueServiceMapper;
    private final DistMaintenanceServiceMapper maintenanceServiceMapper;

    public Set<String> resolveRequiredSkills(String orderType, Long orderId) {
        if (ORDER_ACCESSORY.equals(normalizeOrderType(orderType))) {
            return Collections.emptySet();
        }
        if (ORDER_RESCUE.equals(normalizeOrderType(orderType))) {
            DistRescueOrder order = rescueOrderMapper.selectById(orderId);
            if (order == null || !"0".equals(order.getDelFlag())) {
                throw new ServiceException("救援订单不存在");
            }
            if (order.getRequiredSkillCodes() != null && !order.getRequiredSkillCodes().trim().isEmpty()) {
                return parseRequiredSkills(order.getRequiredSkillCodes(), "救援订单技能快照");
            }
            // Orders created before the snapshot field retain catalog-based
            // matching until they are processed, so deployment does not hide
            // all legacy pending orders at once.
            DistRescueService service = rescueServiceMapper.selectById(order.getServiceId());
            if (service == null || !"0".equals(service.getStatus())) {
                throw new ServiceException("救援订单对应服务已不存在或停用");
            }
            return parseRequiredSkills(service.getRequiredSkillCodes(), "救援服务");
        }
        DistMaintenanceOrder order = maintenanceOrderMapper.selectById(orderId);
        if (order == null || !"0".equals(order.getDelFlag())) {
            throw new ServiceException("维保订单不存在");
        }
        if (order.getRequiredSkillCodes() != null && !order.getRequiredSkillCodes().trim().isEmpty()) {
            return parseRequiredSkills(order.getRequiredSkillCodes(), "维保订单技能快照");
        }
        List<DistMaintenanceOrderItem> items = maintenanceOrderItemMapper.selectList(new LambdaQueryWrapper<DistMaintenanceOrderItem>()
            .eq(DistMaintenanceOrderItem::getOrderId, orderId));
        if (items.isEmpty()) {
            throw new ServiceException("维保订单未包含服务项目，不能开放技师接单");
        }
        Set<Long> serviceIds = items.stream()
            .map(DistMaintenanceOrderItem::getServiceId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        // 历史订单没有技能快照时，必须以当前服务主数据补算资格。这里统一批量读取，
        // 避免一个订单的多个服务项触发多次 selectById；缺失服务仍在下面按原有口径拦截。
        Map<Long, DistMaintenanceService> servicesById = serviceIds.isEmpty() ? Collections.emptyMap()
            : maintenanceServiceMapper.selectList(new LambdaQueryWrapper<DistMaintenanceService>()
                    .in(DistMaintenanceService::getId, serviceIds))
                .stream()
                .filter(Objects::nonNull)
                .filter(service -> service.getId() != null)
                .collect(Collectors.toMap(DistMaintenanceService::getId, service -> service, (left, right) -> left));
        Set<String> result = new LinkedHashSet<>();
        for (DistMaintenanceOrderItem item : items) {
            DistMaintenanceService service = servicesById.get(item.getServiceId());
            if (service == null || !"0".equals(service.getDelFlag()) || !"0".equals(service.getStatus())) {
                throw new ServiceException("维保订单对应服务已不存在或停用");
            }
            result.addAll(parseRequiredSkills(service.getRequiredSkillCodes(), "维保服务"));
        }
        return result;
    }

    public Set<String> parseRequiredSkills(String configuredCodes, String serviceLabel) {
        if (configuredCodes == null || configuredCodes.trim().isEmpty()) {
            throw new ServiceException(serviceLabel + "未配置必需技能，暂不能开放技师接单");
        }
        Set<String> codes = Arrays.stream(configuredCodes.split(",")).map(String::trim).filter(value -> !value.isEmpty())
            .map(value -> ServiceTechnicianSkill.fromCode(value) == null ? null : value.toUpperCase())
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (codes.isEmpty() || codes.contains(null)) {
            throw new ServiceException(serviceLabel + "配置了无效的必需技能");
        }
        return codes;
    }

    public String normalizeOrderType(String value) {
        String type = value == null ? null : value.trim().toUpperCase();
        if (!ORDER_RESCUE.equals(type) && !ORDER_MAINTENANCE.equals(type) && !ORDER_ACCESSORY.equals(type)) {
            throw new ServiceException("订单类型仅支持 RESCUE、MAINTENANCE 或 ACCESSORY");
        }
        return type;
    }
}
