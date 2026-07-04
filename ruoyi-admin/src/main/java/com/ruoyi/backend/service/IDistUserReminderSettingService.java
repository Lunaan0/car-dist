package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.AppUserReminderSettingUpdateDTO;
import com.ruoyi.backend.entity.vo.AppUserReminderSettingVO;

public interface IDistUserReminderSettingService extends IService<DistUserReminderSetting> {

    AppUserReminderSettingVO getReminderSetting(Long userId);

    AppUserReminderSettingVO saveReminderSetting(Long userId, AppUserReminderSettingUpdateDTO dto);
}
