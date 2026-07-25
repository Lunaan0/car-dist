package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.AppStoreMaintenanceReminderQueryDTO;
import com.ruoyi.backend.entity.vo.AppStoreMaintenanceReminderPageVO;

/**
 * 门店端提醒服务。
 *
 * <p>当前先承接门店保养提醒列表，后续若续保提醒也接入真实后端，可继续沿用该服务聚合门店视角的提醒数据。</p>
 */
public interface AppStoreReminderService {

    /**
     * 查询当前店长所属门店的保养提醒列表。
     *
     * @param managerUserId 当前店长用户ID
     * @param queryDTO      分页与标签筛选条件
     * @return 适配门店端页面的数据结构
     */
    AppStoreMaintenanceReminderPageVO listMaintenanceReminders(Long managerUserId,
                                                               AppStoreMaintenanceReminderQueryDTO queryDTO);
}
