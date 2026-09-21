package com.ruoyi.server.service.impl;

import com.ruoyi.server.service.IDistUserRoleService;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistUserRole;
import com.ruoyi.server.mapper.DistUserRoleMapper;
import org.springframework.stereotype.Service;

/**
 * 分销用户推广角色身份 CRUD 服务。
 *
 * <p>当前没有替代实现或额外业务方法，直接暴露 MyBatis-Plus 通用能力，减少空层级。</p>
 */
@Service
public class DistUserRoleServiceImpl extends ServiceImpl<DistUserRoleMapper, DistUserRole> implements IDistUserRoleService {

    private static final String MANAGER_STATUS_EFFECTIVE = "effective";
    private static final java.util.Set<String> MANAGER_WORKFLOW_STATUSES = java.util.Set.of(
        "pending_store_review", "approved_pending_contract", "pending_contract", "rejected");

    /**
     * 同步营销主管资格缓存，但绝不覆盖已经由签约回调写入的生效状态。
     *
     * <p>页面查询和订单事件使用的角色对象可能早于电子签回调。这里把更新限制在数据库当前状态
     * 仍非 effective 的记录上，并且只写资格相关字段，避免旧对象把合同签署结果或其他角色字段覆盖掉。</p>
     *
     * @param managerStatus 需要同步的未生效状态；为 null 时只更新订单进度
     */
    public boolean updateManagerQualificationCache(Long userId, int orderCount,
                                                   int targetCount, String managerStatus) {
        if (userId == null) {
            return false;
        }
        LambdaUpdateWrapper<DistUserRole> update = new LambdaUpdateWrapper<DistUserRole>()
            .eq(DistUserRole::getUserId, userId)
            .set(DistUserRole::getMgrOrderCount, orderCount)
            .set(DistUserRole::getMgrTargetCount, targetCount);
        DistUserRole current = getById(userId);
        boolean workflowInProgress = current != null
            && MANAGER_WORKFLOW_STATUSES.contains(current.getMgrStatus());
        boolean qualificationLost = "not_started".equals(managerStatus);
        if (managerStatus != null && (!workflowInProgress || qualificationLost)) {
            update.and(status -> status.isNull(DistUserRole::getMgrStatus)
                .or().ne(DistUserRole::getMgrStatus, MANAGER_STATUS_EFFECTIVE))
                .set(DistUserRole::getMgrStatus, managerStatus);
        }
        return update(update);
    }
}
