package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.InsuranceClaimSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceCoverageItemSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceFollowupSaveDTO;
import com.ruoyi.server.entity.dto.InsuranceMaterialSaveDTO;
import com.ruoyi.server.entity.dto.InsurancePolicySaveDTO;
import com.ruoyi.server.entity.dto.InsuranceProductSaveDTO;
import com.ruoyi.server.entity.vo.InsurancePolicyVO;
import com.ruoyi.server.entity.vo.InsuranceDashboardVO;
import com.ruoyi.server.entity.vo.InsuranceProductVO;
import com.ruoyi.server.entity.vo.InsuranceCoverageItemVO;
import com.ruoyi.server.entity.vo.InsuranceClaimVO;
import com.ruoyi.server.entity.vo.InsurancePolicyOrderOptionVO;

import java.util.List;

/** 保险方案、保单及保单动态的服务接口。 */
public interface ICarInsuranceService {

    IPage<InsuranceProductVO> listProducts(Integer pageNum, Integer pageSize, String keyword, String status);

    /**
     * 供 App 购车下单页和后台新建保单选择的保险产品；只返回当前启用的方案。
     * 产品快照中的保障项会清理已删除或停用的主数据，无法确认归属的历史配置保持原样。
     */
    List<InsuranceProductVO> listEnabledProductsForApp();

    Long saveProduct(InsuranceProductSaveDTO dto);

    void updateProductStatus(Long id, String status);

    void deleteProduct(Long id);

    IPage<InsuranceCoverageItemVO> listCoverageItems(Integer pageNum, Integer pageSize, String keyword, String status);

    Long saveCoverageItem(InsuranceCoverageItemSaveDTO dto);

    void deleteCoverageItem(Long id);

    IPage<InsurancePolicyVO> listPolicies(Integer pageNum, Integer pageSize, String keyword, String status,
                                           String orderNo, String expiryBefore);

    InsurancePolicyVO getPolicy(Long id);

    /** 查询当前保险经办范围内可关联的车辆订单，前端只展示订单号及业务摘要。 */
    List<InsurancePolicyOrderOptionVO> listPolicyOrderOptions();

    /** 为购车订单幂等创建或返回初保草稿，订单关联创建后不可变更。 */
    Long ensureInitialDraftForOrder(Long orderId);

    Long savePolicy(InsurancePolicySaveDTO dto);

    /** 确认有效保单已经实际到账，作为保险业绩统计的唯一入账条件。 */
    void confirmPayment(Long policyId);

    InsuranceDashboardVO dashboard();

    IPage<InsurancePolicyVO> listRenewalTasks(Integer pageNum, Integer pageSize, Integer days);

    IPage<InsuranceClaimVO> listClaims(Integer pageNum, Integer pageSize, String status);

    void addMaterial(InsuranceMaterialSaveDTO dto);

    void addFollowup(InsuranceFollowupSaveDTO dto);

    void addClaim(InsuranceClaimSaveDTO dto);

    /**
     * 更新已登记理赔案件的当前处理信息。
     * 理赔案件归属保单在创建后不能变更，避免通过编辑将案件转移到其他保单。
     */
    void updateClaim(Long id, InsuranceClaimSaveDTO dto);

}
