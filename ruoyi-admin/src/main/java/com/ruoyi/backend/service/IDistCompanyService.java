package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.dto.DistCompanySaveDTO;
import com.ruoyi.backend.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.backend.entity.vo.DistCompanyManageVO;
import com.ruoyi.backend.entity.vo.DistCompanyOptionVO;
import com.ruoyi.backend.entity.vo.DistCompanyTemplateValidationVO;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;

import java.util.List;

/**
 * 集团、分公司和腾讯电子签主体的主数据服务。
 *
 * <p>公司主体是合同签署和分销账号归属的唯一来源。腾讯电子签的企业身份、经办人、
 * 企业签署人和印章只保存在该主数据中，部署配置不再维护企业 Map。</p>
 */
public interface IDistCompanyService {

    IPage<DistCompanyManageVO> listPage(Integer pageNum, Integer pageSize,
                                         String keyword, String companyType, String status);

    DistCompanyManageVO getManageInfo(Long id);

    List<DistCompanyOptionVO> listOptions(String companyType);

    /**
     * 返回指定层级的主体完整快照，供审核诊断区分停用、区域缺失和区域不匹配。
     * 该方法不用于普通下拉框，不能替换 listOptions 的“仅启用主体”语义。
     */
    List<DistCompany> listBindingCandidates(String companyType);

    Long saveCompany(DistCompanySaveDTO dto);

    void removeCompany(Long id);

    void attachFile(Long id, String fileType, ObjectStorageUploadVo upload);

    /** 只联机核验企业身份、经办人和印章；成功后主体进入可签署状态。 */
    void verifyTencentConfiguration(Long id);

    /** 按公司主体×合同模板单独联机核验并持久化结果。 */
    DistCompanyTemplateValidationVO verifyTencentTemplate(Long companyId, Long templateId);

    /** 返回该主体可用合同模板的独立校验状态；停用模板不参与结果。 */
    List<DistCompanyTemplateValidationVO> listTencentTemplateValidations(Long companyId);

    List<DistContractTemplate> listTemplates(String providerCode, String enabled);

    Long saveTemplate(DistContractTemplateSaveDTO dto);

    void removeTemplate(Long id);

    DistCompany getRequired(Long id);

    DistCompany resolveByStoreId(Long storeId);

    DistCompany resolveForUser(Long userId);
}
