package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseActualFeeDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMaterialReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseTempPlateReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMortgageDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseTempPlateSaveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseFormalDocRejectDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseFormalDocReviewDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseMaterialSaveDTO;
import com.ruoyi.server.entity.dto.CarOrderLicensePageDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseProgressDTO;
import com.ruoyi.server.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.server.entity.dto.OwnerLicenseSelectionReviewDTO;
import com.ruoyi.server.entity.vo.CarOrderLicenseDetailVO;
import com.ruoyi.server.entity.vo.CarOrderLicenseMaterialVO;
import com.ruoyi.server.entity.vo.CarOrderLicensePageVO;
import com.ruoyi.server.entity.vo.CarOrderLicenseStatisticsVO;

import java.nio.file.Path;

/** 后台牌证办理服务。 */
public interface ICarOrderLicenseService {
    IPage<CarOrderLicensePageVO> listPage(CarOrderLicensePageDTO query);
    CarOrderLicenseDetailVO getDetail(Long id);
    Long createForOrder(Long orderId);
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
    void reviewFormalDocument(CarOrderLicenseFormalDocReviewDTO dto);
    void complete(Long id);
    CarOrderLicenseStatisticsVO statistics();
}
