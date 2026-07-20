package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.CarInsuranceCoverageItem;
import com.ruoyi.backend.entity.domain.CarInsuranceProduct;
import com.ruoyi.backend.entity.dto.InsuranceClaimSaveDTO;
import com.ruoyi.backend.entity.dto.InsuranceCoverageItemSaveDTO;
import com.ruoyi.backend.entity.dto.InsuranceFollowupSaveDTO;
import com.ruoyi.backend.entity.dto.InsuranceMaterialSaveDTO;
import com.ruoyi.backend.entity.dto.InsurancePolicySaveDTO;
import com.ruoyi.backend.entity.dto.InsuranceProductSaveDTO;
import com.ruoyi.backend.entity.vo.InsurancePolicyVO;

/** 保险方案、保单及保单动态的服务接口。 */
public interface ICarInsuranceService {

    IPage<CarInsuranceProduct> listProducts(Integer pageNum, Integer pageSize, String keyword, String status);

    Long saveProduct(InsuranceProductSaveDTO dto);

    void deleteProduct(Long id);

    IPage<CarInsuranceCoverageItem> listCoverageItems(Integer pageNum, Integer pageSize, String keyword, String status);

    Long saveCoverageItem(InsuranceCoverageItemSaveDTO dto);

    void deleteCoverageItem(Long id);

    IPage<InsurancePolicyVO> listPolicies(Integer pageNum, Integer pageSize, String keyword, String status,
                                           String expiryBefore);

    InsurancePolicyVO getPolicy(Long id);

    Long savePolicy(InsurancePolicySaveDTO dto);

    void addMaterial(InsuranceMaterialSaveDTO dto);

    void addFollowup(InsuranceFollowupSaveDTO dto);

    void addClaim(InsuranceClaimSaveDTO dto);
}
