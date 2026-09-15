package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistElectronicSignChannelConfig;
import lombok.Data;

import java.util.List;

/** 管理端渠道配置展示，版本历史按同一配置编码聚合。 */
@Data
public class ElectronicSignChannelConfigVO {
    private DistElectronicSignChannelConfig config;
    private String companyName;
    private String flowConfigCode;
    private String templateCode;
    private String templateVersion;
    private List<DistElectronicSignChannelConfig> versions;
}
