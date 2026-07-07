package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.backend.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.DistMaterialPublishDTO;

import java.util.List;

public interface IDistMaterialService extends IService<DistMaterial> {

    IPage<DistMaterial> listPage(DistMaterialPageDTO pageDTO);

    List<DistMaterial> listByQuery(DistMaterialPageDTO pageDTO);

    void addMaterial(DistMaterial material);

    void editMaterial(DistMaterial material);

    void removeMaterial(Long[] ids);

    void auditMaterial(DistMaterialAuditDTO auditDTO);

    void publishMaterial(DistMaterialPublishDTO publishDTO);

    void offlineMaterial(DistMaterialOfflineDTO offlineDTO);

    IPage<DistMaterial> listAppPage(DistMaterialPageDTO pageDTO);

    DistMaterial getAppDetail(Long id);
}
