package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistMessageNotifyConfigDTO;
import com.ruoyi.backend.entity.dto.DistMessageNotifyTestSmsDTO;
import com.ruoyi.extend.model.AliyunSmsSendResult;

import java.util.Map;

/**
 * 分销业务短信通知配置服务。
 *
 * <p>管理端配置包含敏感凭证和模板映射；运行时配置仅返回发送所需且已规范化的有效参数。
 * 短信发送统一经本服务进入阿里云适配层，以保证场景校验、模板参数和发送流水口径一致。</p>
 */
public interface IDistMessageNotifyConfigService {

    /** @return 管理端完整配置，可用于编辑 */
    DistMessageNotifyConfigDTO getConfig();

    /** @return 已启用且适合业务代码读取的运行时配置 */
    DistMessageNotifyConfigDTO getRuntimeConfig();

    /** @param dto 管理端提交的短信通道、签名、模板和场景配置 */
    void saveConfig(DistMessageNotifyConfigDTO dto);

    /**
     * 使用指定号码发送测试短信，仅验证当前配置可用性。
     *
     * @param dto 测试场景、手机号和可选模板参数
     * @return 第三方发送结果
     */
    AliyunSmsSendResult sendTestSms(DistMessageNotifyTestSmsDTO dto);

    /**
     * 按业务场景发送短信。
     *
     * @param sceneCode 已配置的业务场景编码
     * @param phoneNumber 接收手机号
     * @param templateParams 模板变量原始值
     * @param outId 业务侧幂等关联号
     * @return 第三方发送结果
     */
    AliyunSmsSendResult sendSceneSms(String sceneCode, String phoneNumber, Map<String, String> templateParams, String outId);
}
