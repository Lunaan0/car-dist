package com.ruoyi.backend.service.impl;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.common.utils.StringUtils;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * 预警规则扫描阶段使用的统一候选模型。
 *
 * <p>该对象只在运营预警实现包内流转，不属于接口响应或数据库实体。使用链式赋值是为了让每条规则的
 * 业务字段集中展示，同时避免在主服务中保留上百行无业务含义的手写 setter。</p>
 */
@Setter
@Accessors(chain = true)
final class OpsWarningCandidate {

    String warningCode;
    String warningType;
    String warningName;
    String severity;
    String businessType;
    Long businessId;
    String businessNo;
    Long relatedOrderId;
    Long subjectUserId;
    String subjectName;
    String subjectPhone;
    Long storeId;
    String storeName;
    String regionText;
    String warningTitle;
    String warningContent;
    String metricValue;
    Integer overdueDays;

    /**
     * 一次性补齐预警主体和门店快照，确保六类扫描规则采用相同的显示兜底口径。
     */
    OpsWarningCandidate applySubjectStoreContext(Long subjectUserId, DistUser user,
                                                 Long storeId, DistStore store) {
        return setSubjectUserId(subjectUserId)
            .setSubjectName(resolveDisplayName(user))
            .setSubjectPhone(user == null ? null : user.getPhone())
            .setStoreId(storeId)
            .setStoreName(store == null ? "-" : safeValue(store.getStoreName()))
            .setRegionText(buildRegionText(user));
    }

    private String resolveDisplayName(DistUser user) {
        if (user == null) {
            return "-";
        }
        if (StringUtils.isNotEmpty(user.getRealName())) {
            return user.getRealName().trim();
        }
        if (StringUtils.isNotEmpty(user.getUsername())) {
            return user.getUsername().trim();
        }
        return "ID:" + user.getId();
    }

    private String buildRegionText(DistUser user) {
        if (user == null) {
            return "-";
        }
        List<String> regions = new ArrayList<>();
        if (StringUtils.isNotEmpty(user.getProvinceName())) {
            regions.add(user.getProvinceName().trim());
        }
        if (StringUtils.isNotEmpty(user.getCityName())) {
            regions.add(user.getCityName().trim());
        }
        if (StringUtils.isNotEmpty(user.getDistrictName())) {
            regions.add(user.getDistrictName().trim());
        }
        return regions.isEmpty() ? "-" : String.join("/", regions);
    }

    private String safeValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
