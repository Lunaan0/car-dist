package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistContractFlowConfig;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.DistContractFlowConfigSaveDTO;
import com.ruoyi.backend.entity.vo.DistContractFlowConfigVO;

import java.util.List;
import java.util.Map;

public interface IDistContractFlowConfigService {
    IPage<DistContractFlowConfigVO> page(Integer pageNum, Integer pageSize, String contractType,
                                         String scopeType, String status, Long companyId);

    DistContractFlowConfigVO get(Long id);

    Long createDraft(DistContractFlowConfigSaveDTO dto);

    void updateDraft(DistContractFlowConfigSaveDTO dto);

    Long copy(Long id);

    Map<String, Object> validate(Long id);

    void publish(Long id);

    void disable(Long id);

    List<DistContractTemplate> templateOptions(String providerCode);

    Map<String, Object> metadata();

    List<String> fieldSources();

    Map<String, Object> resolutionPreview(String contractType, Long companyId, String roleType, String bizType);
}
