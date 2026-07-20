package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.SalesmanMaterialQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialDetailVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialFilterVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialPageVO;

/** 业务员 App 推广素材读取服务。 */
public interface SalesmanMaterialService {

    SalesmanMaterialPageVO listForSalesman(Long salesmanId, SalesmanMaterialQueryDTO queryDTO);

    SalesmanMaterialDetailVO getDetailForSalesman(Long salesmanId, Long materialId);

    SalesmanMaterialFilterVO listFiltersForSalesman(Long salesmanId, String materialType);
}
