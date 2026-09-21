package com.ruoyi.server.support;

import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.utils.DistUserDisplayUtils;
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
public final class OpsWarningCandidate {

    public String warningCode;
    public String warningType;
    public String warningName;
    public String severity;
    public String businessType;
    public Long businessId;
    public String businessNo;
    public Long relatedOrderId;
    public Long subjectUserId;
    public String subjectName;
    public String subjectPhone;
    public Long storeId;
    public String storeName;
    public String regionText;
    public String warningTitle;
    public String warningContent;
    public String metricValue;
    public Integer overdueDays;

    /**
     * 一次性补齐预警主体和门店快照，确保六类扫描规则采用相同的显示兜底口径。
     */
    public OpsWarningCandidate applySubjectStoreContext(Long subjectUserId, DistUser user,
                                                 Long storeId, DistStore store) {
        return setSubjectUserId(subjectUserId)
            .setSubjectName(DistUserDisplayUtils.displayNameOrDefault(
                user, user == null ? "-" : "ID:" + user.getId()))
            .setSubjectPhone(user == null ? null : user.getPhone())
            .setStoreId(storeId)
            .setStoreName(store == null ? "-" : safeValue(store.getStoreName()))
            .setRegionText(buildRegionText(user));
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
