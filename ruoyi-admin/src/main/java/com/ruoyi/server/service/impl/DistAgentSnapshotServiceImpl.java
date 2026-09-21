package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistAgentSnapshotService;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistAgentSnapshot;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.mapper.DistAgentSnapshotMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DistAgentSnapshotServiceImpl extends ServiceImpl<DistAgentSnapshotMapper, DistAgentSnapshot> implements IDistAgentSnapshotService {

    private final ObjectMapper objectMapper;

    /**
     * 保存订单创建时的代理链路快照。
     *
     * <p>链路节点仅保留用户主键、层级和角色这三个计算分佣必需的事实字段，
     * 不保存姓名、手机号等会变化或包含个人信息的展示数据。空链路仍保存为 {@code []}，
     * 以区分“已完成快照但没有上级”与“订单尚未生成快照”。</p>
     */
    public void createSnapshot(Long orderId, Long customerUserId, List<DistUser> chain) {
        if (orderId == null) {
            throw new ServiceException("订单ID不能为空");
        }
        if (customerUserId == null) {
            throw new ServiceException("客户用户ID不能为空");
        }

        DistAgentSnapshot snapshot = new DistAgentSnapshot();
        snapshot.setOrderId(orderId);
        snapshot.setCustomerUserId(customerUserId);

        List<Map<String, Object>> chainList = new ArrayList<>();
        if (chain != null) {
            for (DistUser user : chain) {
                Map<String, Object> node = new LinkedHashMap<>();
                node.put("level", user.getLevel());
                node.put("userId", user.getId());
                node.put("role", user.getRoleType());
                chainList.add(node);
            }
        }
        snapshot.setChainOfSix(serializeChain(chainList));

        if (!save(snapshot)) {
            throw new ServiceException("保存代理链路快照失败");
        }
    }

    /**
     * 将受控的链路节点序列化为 JSON。
     *
     * <p>节点先映射为固定字段，再交由 Jackson 序列化；这样既能限制快照结构，
     * 也能遵循层级和角色枚举的 {@code @JsonValue} 持久化编码。</p>
     */
    private String serializeChain(List<Map<String, Object>> chainList) {
        try {
            return objectMapper.writeValueAsString(chainList);
        } catch (JsonProcessingException exception) {
            throw new ServiceException("序列化订单分销链路快照失败");
        }
    }
}
