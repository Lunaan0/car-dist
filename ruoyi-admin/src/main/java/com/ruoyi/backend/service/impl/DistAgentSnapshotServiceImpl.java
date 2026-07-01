package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistAgentSnapshot;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistAgentSnapshotMapper;
import com.ruoyi.backend.service.IDistAgentSnapshotService;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DistAgentSnapshotServiceImpl extends ServiceImpl<DistAgentSnapshotMapper, DistAgentSnapshot> implements IDistAgentSnapshotService {

    @Override
    public void createSnapshot(Long orderId, Long customerUserId, List<DistUser> chain) {
        DistAgentSnapshot snapshot = new DistAgentSnapshot();
        snapshot.setOrderId(orderId);
        snapshot.setCustomerUserId(customerUserId);

        List<Map<String, Object>> chainList = new ArrayList<>();
        for (DistUser user : chain) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("level", user.getLevel());
            node.put("userId", user.getId());
            node.put("role", user.getRoleType());
            chainList.add(node);
        }
        // 简单 JSON 序列化（无第三方依赖）
        snapshot.setChainOfSix(toJson(chainList));

        if (!save(snapshot)) {
            throw new ServiceException("保存代理链路快照失败");
        }
    }

    private String toJson(List<Map<String, Object>> chainList) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < chainList.size(); i++) {
            if (i > 0) sb.append(",");
            Map<String, Object> node = chainList.get(i);
            sb.append("{");
            sb.append("\"level\":").append(node.get("level")).append(",");
            sb.append("\"userId\":").append(node.get("userId")).append(",");
            sb.append("\"role\":\"").append(node.get("role")).append("\"");
            sb.append("}");
        }
        sb.append("]");
        return sb.toString();
    }
}