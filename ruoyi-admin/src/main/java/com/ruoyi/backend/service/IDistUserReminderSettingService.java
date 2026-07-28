package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUserReminderSetting;
import com.ruoyi.backend.entity.dto.AppUserReminderSettingUpdateDTO;
import com.ruoyi.backend.entity.vo.AppUserReminderSettingVO;

import java.util.List;

/**
 * App 用户提醒偏好设置服务。
 *
 * <p>设置按用户主键隔离，读取不存在的记录时由实现提供默认值；保存时仅允许更新当前用户自己的偏好，
 * 不应通过该入口修改通知渠道的全局开关或其他用户设置。</p>
 */
public interface IDistUserReminderSettingService extends IService<DistUserReminderSetting> {

    AppUserReminderSettingVO getReminderSetting(Long userId);

    AppUserReminderSettingVO saveReminderSetting(Long userId, AppUserReminderSettingUpdateDTO dto);

    AppUserReminderSettingVO recordWechatSubscribeAuthorization(Long userId, List<String> acceptedTemplateIds, String subscribeMode);

    void consumeWechatSubscribeAuthorization(Long userId, String templateId);
}
