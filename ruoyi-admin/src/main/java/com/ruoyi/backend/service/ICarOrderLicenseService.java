package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;

/** 后台牌证办理服务。 */
public interface ICarOrderLicenseService {
    IPage<CarOrderLicensePageVO> listPage(CarOrderLicensePageDTO query);
    CarOrderLicenseDetailVO getDetail(Long id);
    Long createForOrder(Long orderId);
    void saveMaterials(CarOrderLicenseMaterialDTO dto);
    void updateProgress(CarOrderLicenseProgressDTO dto);
    void saveSelection(CarOrderLicenseSelectionDTO dto);
    void archive(CarOrderLicenseArchiveDTO dto);
    void complete(Long id);
    CarOrderLicenseStatisticsVO statistics();
}
