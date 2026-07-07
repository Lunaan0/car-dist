package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.vo.DeliveryOwnerPreviewVO;

public interface IDeliveryRuleConfigService {

    DeliveryRuleConfigDTO getConfig();

    void saveConfig(DeliveryRuleConfigDTO dto);

    DeliveryOwnerPreviewVO resolveDeliveryOwnerPreview(Long orderUserId, Long storeId);
}
