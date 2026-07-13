package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;

/**
 * 分销业务场景通知分发服务。
 *
 * <p>服务根据场景配置将同一业务事件分发到站内消息、短信或其他已启用通道；
 * 调用方应提供稳定的业务关联号，用于发送记录追踪和幂等处理。</p>
 */
public interface IDistMessageNotifyService {

    /**
     * 分发一条业务场景通知。
     *
     * @param dto 场景、接收人、模板参数和业务关联信息
     * @return 各通知通道的实际分发结果
     */
    DistMessageNotifyDispatchVO dispatchSceneNotification(DistMessageNotifyDispatchDTO dto);
}
