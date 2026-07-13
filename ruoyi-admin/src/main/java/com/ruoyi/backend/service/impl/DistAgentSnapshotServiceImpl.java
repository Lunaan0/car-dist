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
public class DistAgentSnapshotServiceImpl extends ServiceImpl<DistAgentSnapshotMapper, DistAgentSnapshot>
    implements IDistAgentSnapshotService {

    /**
     * 保存订单创建时的代理链路快照。
     *
     * <p>链路节点仅保留用户主键、层级和角色这三个计算分佣必需的事实字段，
     * 不保存姓名、手机号等会变化或包含个人信息的展示数据。空链路仍保存为 {@code []}，
     * 以区分“已完成快照但没有上级”与“订单尚未生成快照”。</p>
     */
    @Override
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
        snapshot.setChainOfSix(toJson(chainList));

        if (!save(snapshot)) {
            throw new ServiceException("保存代理链路快照失败");
        }
    }

    /**
     * 将受控的链路节点序列化为 JSON。
     *
     * <p>节点字段均来自枚举或数据库主键，不接受外部字符串输入，因此这里维持轻量的手工序列化，
     * 并严格限制输出结构，避免快照字段随 {@code DistUser} 实体演进而意外扩张。</p>
     */
    private String toJson(List<Map<String, Object>> chainList) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < chainList.size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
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
