package com.ruoyi.server.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.domain.DistUserChangeLog;
import com.ruoyi.server.mapper.DistUserChangeLogMapper;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/** 统一记录分销成员档案和组织关系的变更快照。 */
@Component
@RequiredArgsConstructor
public class DistUserChangeLogService {

    private final DistUserChangeLogMapper distUserChangeLogMapper;
    private final ObjectMapper objectMapper;

    public void record(Long userId, String changeType, String actionName, DistUser before, DistUser after,
                String summary, String remark) {
        record(userId, changeType, actionName, before, after, summary, remark,
            SecurityUtils.getUsername(), SecurityUtils.getUserId());
    }

    /** App 或短信验证发起的凭据变更没有后台 sys_user，操作人由已验证的业务入口提供。 */
    public void record(Long userId, String changeType, String actionName, DistUser before, DistUser after,
                String summary, String remark, String operatorName, Long operatorSysUserId) {
        DistUserChangeLog log = new DistUserChangeLog();
        log.setUserId(userId);
        log.setChangeType(changeType);
        log.setActionName(actionName);
        log.setChangeSummary(summary);
        log.setBeforeSnapshot(toSnapshot(before));
        log.setAfterSnapshot(toSnapshot(after));
        log.setOperatorName(operatorName);
        log.setOperatorSysUserId(operatorSysUserId);
        log.setRemark(normalizeText(remark));
        log.setCreateTime(new Date());
        distUserChangeLogMapper.insert(log);
    }

    private String toSnapshot(DistUser user) {
        if (user == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        // 快照仅保留排查组织变更需要的字段，敏感证件和密码等信息不得写入日志。
        snapshot.put("id", user.getId());
        snapshot.put("username", user.getUsername());
        snapshot.put("realName", user.getRealName());
        snapshot.put("phone", user.getPhone());
        snapshot.put("roleType", user.getRoleType() != null ? user.getRoleType().getCode() : null);
        snapshot.put("level", user.getLevel() != null ? user.getLevel().getCode() : null);
        snapshot.put("parentId", user.getParentId());
        snapshot.put("storeId", user.getStoreId());
        snapshot.put("status", user.getStatus());
        snapshot.put("jobStatus", user.getJobStatus());
        snapshot.put("provinceName", user.getProvinceName());
        snapshot.put("cityName", user.getCityName());
        snapshot.put("districtName", user.getDistrictName());
        snapshot.put("lastTransferTime", user.getLastTransferTime());
        snapshot.put("remark", user.getRemark());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            // 序列化异常不能阻断主业务事务，退回稳定的键值文本仍可用于人工审计。
            return snapshot.toString();
        }
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
