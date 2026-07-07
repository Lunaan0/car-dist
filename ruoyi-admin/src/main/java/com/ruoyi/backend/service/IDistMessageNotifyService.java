package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DistMessageNotifyDispatchDTO;
import com.ruoyi.backend.entity.vo.DistMessageNotifyDispatchVO;

public interface IDistMessageNotifyService {

    DistMessageNotifyDispatchVO dispatchSceneNotification(DistMessageNotifyDispatchDTO dto);
}
