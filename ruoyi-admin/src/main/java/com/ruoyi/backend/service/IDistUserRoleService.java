package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistUserRole;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 分销用户推广角色身份服务。
 *
 * <p>该表保存车主、经理等推广身份及其当前资格状态，用于界面展示和后续资格判断。
 * 历史奖励、合同与订单仍应保留各自产生时的快照，不能因角色状态变化而重写历史业务事实。</p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistUserRoleService extends IService<DistUserRole> {

}
