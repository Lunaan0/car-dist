package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseActualFeeDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialReviewDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseTempPlateReviewDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMortgageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseTempPlateSaveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseFormalDocRejectDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.entity.dto.OwnerLicenseSelectionReviewDTO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseMaterialVO;
import com.ruoyi.backend.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.backend.entity.vo.CarOrderLicenseStatisticsVO;

import java.nio.file.Path;

/** 后台牌证办理服务。 */
public interface ICarOrderLicenseService {
    IPage<CarOrderLicensePageVO> listPage(CarOrderLicensePageDTO query);
    CarOrderLicenseDetailVO getDetail(Long id);
    Long createForOrder(Long orderId);
    /** 为已交付的免费车创建简化上牌工单，不依赖普通订单的定金、合同和算价快照。 */
    Long createFreeCarForOrder(Long orderId, String vin);
    /** 从免费车兑换记录读取已核验 VIN，按订单幂等获取牌证工单。 */
    Long ensureFreeCarForOrder(Long orderId);
    Long addMaterial(Long licenseId, CarOrderLicenseMaterialSaveDTO dto);
    void reviewMaterial(CarOrderLicenseMaterialReviewDTO dto);
    void reviewTempPlate(CarOrderLicenseTempPlateReviewDTO dto);
    void saveTempPlate(CarOrderLicenseTempPlateSaveDTO dto);
    void updateMortgage(CarOrderLicenseMortgageDTO dto);
    java.util.List<CarOrderLicenseMaterialVO> listMaterials(Long licenseId);
    String getPresignedObjectUrl(Long licenseId, String objectKey);
    String getPresignedDownloadUrl(Long licenseId, String objectKey);
    String getDeliveryMaterialPreviewUrl(Long licenseId, Long materialId);
    String getDeliveryMaterialDownloadUrl(Long licenseId, Long materialId);
    Path getObjectPreviewFile(Long licenseId, String objectKey);
    void updateProgress(CarOrderLicenseProgressDTO dto);
    void saveSelection(CarOrderLicenseSelectionDTO dto);
    void reviewOwnerSelection(OwnerLicenseSelectionReviewDTO dto);
    void recordActualFees(CarOrderLicenseActualFeeDTO dto);
    void archive(CarOrderLicenseArchiveDTO dto);
    void rejectFormalDocuments(CarOrderLicenseFormalDocRejectDTO dto);
    void complete(Long id);
    CarOrderLicenseStatisticsVO statistics();
}
