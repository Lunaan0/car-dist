package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistCompanySaveDTO;
import com.ruoyi.backend.entity.dto.DistContractTemplateSaveDTO;
import com.ruoyi.backend.entity.vo.DistCompanyManageVO;
import com.ruoyi.backend.entity.vo.DistCompanyOptionVO;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.mapper.DistContractTemplateMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.IDistCompanyService;
import com.ruoyi.backend.service.RegionalAgentOrganizationService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.extend.entity.vo.ObjectStorageUploadVo;
import lombok.RequiredArgsConstructor;
import com.ruoyi.common.utils.bean.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 公司主体、电子签主体和合同模板的后台维护实现。 */
@Service
@RequiredArgsConstructor
public class DistCompanyServiceImpl extends ServiceImpl<DistCompanyMapper, DistCompany>
    implements IDistCompanyService {

    private static final List<String> COMPANY_TYPES = List.of("group", "province", "city", "district", "store");
    private static final List<String> REQUIRED_TENCENT_TEMPLATE_KEYS = List.of(
        "car_purchase", "store_cooperation", "area_authorization",
        "province_operation", "city_operation", "district_operation");
    private static final Map<String, String> PARENT_TYPES = Map.of(
        "province", "group",
        "city", "province",
        "district", "city",
        "store", "district"
    );

    private final DistCompanyMapper companyMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistUserMapper userMapper;
    private final DistStoreMapper storeMapper;
    private final DistContractSignRecordMapper contractMapper;
    private final TencentEssElectronicSignProvider tencentEssProvider;
    private final RegionalAgentOrganizationService regionalAgentOrganizationService;

    @Override
    public IPage<DistCompanyManageVO> listPage(Integer pageNum, Integer pageSize,
                                               String keyword, String companyType, String status) {
        IPage<DistCompany> source = companyMapper.selectPage(
            new Page<>(normalizePage(pageNum), normalizeSize(pageSize)),
            new LambdaQueryWrapper<DistCompany>()
                .and(StringUtils.hasText(keyword), wrapper -> wrapper
                    .like(DistCompany::getCompanyName, keyword.trim())
                    .or().like(DistCompany::getUnifiedSocialCreditCode, keyword.trim())
                    .or().like(DistCompany::getTencentOrganizationId, keyword.trim()))
                .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
                .eq(StringUtils.hasText(status), DistCompany::getStatus, status)
                .orderByAsc(DistCompany::getCompanyType)
                .orderByAsc(DistCompany::getId));
        Map<Long, String> names = new HashMap<>();
        for (DistCompany company : source.getRecords()) {
            if (company.getParentId() != null && !names.containsKey(company.getParentId())) {
                DistCompany parent = companyMapper.selectById(company.getParentId());
                names.put(company.getParentId(), parent == null ? "" : parent.getCompanyName());
            }
        }
        Page<DistCompanyManageVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(source.getRecords().stream().map(item -> toManageVo(item, names)).toList());
        return result;
    }

    @Override
    public DistCompanyManageVO getManageInfo(Long id) {
        DistCompany company = getRequired(id);
        Map<Long, String> names = new HashMap<>();
        if (company.getParentId() != null) {
            DistCompany parent = companyMapper.selectById(company.getParentId());
            names.put(company.getParentId(), parent == null ? "" : parent.getCompanyName());
        }
        return toManageVo(company, names);
    }

    @Override
    public List<DistCompanyOptionVO> listOptions(String companyType) {
        return companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getStatus, "0")
                .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
                .orderByAsc(DistCompany::getCompanyType)
                .orderByAsc(DistCompany::getCompanyName))
            .stream().map(this::toOptionVo).toList();
    }

    @Override
    public List<DistCompany> listBindingCandidates(String companyType) {
        return companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(StringUtils.hasText(companyType), DistCompany::getCompanyType, companyType)
            .orderByAsc(DistCompany::getStatus)
            .orderByAsc(DistCompany::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveCompany(DistCompanySaveDTO dto) {
        validateCompanyType(dto.getCompanyType());
        DistCompany entity = dto.getId() == null ? new DistCompany() : getRequired(dto.getId());
        validateParentAndStore(dto, entity);
        validateUniqueIdentity(dto, entity.getId());
        String oldTencentFingerprint = tencentFingerprint(entity);
        String oldIdCard = entity.getLegalPersonIdCardNo();
        BeanUtils.copyProperties(dto, entity, "id", "legalPersonIdCardNo", "tencentStatus");
        // 这两个字段在数据库中都有唯一索引。前端表单未填写时通常传空字符串，
        // 必须在落库前转换为 NULL；否则空字符串会被数据库当成一个真实值，
        // 第二个未填写主体就会触发唯一键冲突。NULL 则允许多个主体同时缺省。
        entity.setUnifiedSocialCreditCode(normalizeNullableText(dto.getUnifiedSocialCreditCode()));
        entity.setTencentOrganizationId(normalizeNullableText(dto.getTencentOrganizationId()));
        if (StringUtils.hasText(dto.getLegalPersonIdCardNo())) {
            entity.setLegalPersonIdCardNo(dto.getLegalPersonIdCardNo().trim());
        } else {
            entity.setLegalPersonIdCardNo(oldIdCard);
        }
        entity.setCompanyType(dto.getCompanyType().trim());
        entity.setCompanyName(dto.getCompanyName().trim());
        entity.setStatus(normalizeStatus(dto.getStatus()));
        entity.setTencentStatus(resolveTencentStatus(entity, dto.getTencentStatus(),
            !Objects.equals(oldTencentFingerprint, tencentFingerprint(entity))));
        entity.setCreateBy(entity.getId() == null ? SecurityUtils.getUsername() : entity.getCreateBy());
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            companyMapper.insert(entity);
        } else {
            companyMapper.updateById(entity);
        }
        // 主体新增或上级关系变化后，立即按行政区域重算代理账号父链；缺少真实上级时继续挂集团主公司。
        regionalAgentOrganizationService.refreshRegionalAgentParents();
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeCompany(Long id) {
        DistCompany company = getRequired(id);
        if (companyMapper.selectCount(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getParentId, id)) > 0) {
            throw new ServiceException("该主体仍有下级主体，不能删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<DistUser>().eq(DistUser::getCompanyId, id)) > 0) {
            throw new ServiceException("该主体仍绑定分销账号，请先解除账号绑定");
        }
        if (contractMapper.selectCount(new LambdaQueryWrapper<com.ruoyi.backend.entity.domain.DistContractSignRecord>()
            .eq(com.ruoyi.backend.entity.domain.DistContractSignRecord::getCompanyId, id)) > 0) {
            throw new ServiceException("该主体已有合同签署记录，只能停用不能删除");
        }
        if (company.getStoreId() != null) {
            throw new ServiceException("门店主体是门店主数据的主体快照，只能停用不能删除");
        }
        companyMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void attachFile(Long id, String fileType, ObjectStorageUploadVo upload) {
        DistCompany company = getRequired(id);
        if (!"businessLicense".equals(fileType) && !"seal".equals(fileType)) {
            throw new ServiceException("不支持的主体文件类型");
        }
        if (upload == null || !StringUtils.hasText(upload.getObjectKey())) {
            throw new ServiceException("主体文件上传结果为空");
        }
        if ("businessLicense".equals(fileType)) {
            company.setBusinessLicenseObjectKey(upload.getObjectKey());
            company.setBusinessLicenseFileName(upload.getOriginalFilename());
        } else {
            company.setSealObjectKey(upload.getObjectKey());
            company.setSealFileName(upload.getOriginalFilename());
        }
        company.setUpdateBy(SecurityUtils.getUsername());
        companyMapper.updateById(company);
    }

    @Override
    public void verifyTencentConfiguration(Long id) {
        DistCompany company = getRequired(id);
        try {
            assertLocalTencentCompanyReady(company);
            List<DistContractTemplate> templates = templateMapper.selectList(
                new LambdaQueryWrapper<DistContractTemplate>()
                    .eq(DistContractTemplate::getProviderCode, "tencent_ess")
                    .eq(DistContractTemplate::getEnabled, "1"));
            assertRequiredTemplatesReady(templates);
            tencentEssProvider.verifyCompanyConfiguration(company, templates);
            updateTencentStatus(company, "ready");
        } catch (RuntimeException exception) {
            updateTencentStatus(company, hasCompleteTencentIdentity(company)
                ? "pending_verification" : "unconfigured");
            throw exception;
        }
    }

    @Override
    public List<DistContractTemplate> listTemplates(String providerCode, String enabled) {
        return templateMapper.selectList(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(StringUtils.hasText(providerCode), DistContractTemplate::getProviderCode, providerCode)
            .eq(StringUtils.hasText(enabled), DistContractTemplate::getEnabled, enabled)
            .orderByAsc(DistContractTemplate::getTemplateKey));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveTemplate(DistContractTemplateSaveDTO dto) {
        DistContractTemplate entity = dto.getId() == null ? new DistContractTemplate() : templateMapper.selectById(dto.getId());
        if (entity == null) {
            throw new ServiceException("合同模板不存在");
        }
        BeanUtils.copyProperties(dto, entity, "id");
        entity.setTemplateKey(dto.getTemplateKey().trim());
        entity.setTemplateName(dto.getTemplateName().trim());
        entity.setProviderCode(StringUtils.hasText(dto.getProviderCode()) ? dto.getProviderCode().trim() : "tencent_ess");
        entity.setEnabled(StringUtils.hasText(dto.getEnabled()) ? dto.getEnabled() : "1");
        entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) {
            entity.setCreateBy(SecurityUtils.getUsername());
            templateMapper.insert(entity);
        } else {
            templateMapper.updateById(entity);
        }
        // 模板 ID、版本或参与方控件关系变化后，所有已就绪主体都必须重新联机校验。
        companyMapper.update(null, new LambdaUpdateWrapper<DistCompany>()
            .eq(DistCompany::getTencentStatus, "ready")
            .set(DistCompany::getTencentStatus, "pending_verification"));
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeTemplate(Long id) {
        if (templateMapper.deleteById(id) == 0) {
            throw new ServiceException("合同模板不存在");
        }
    }

    @Override
    public DistCompany getRequired(Long id) {
        if (id == null) {
            throw new ServiceException("主体 ID 不能为空");
        }
        DistCompany company = companyMapper.selectById(id);
        if (company == null) {
            throw new ServiceException("分公司主体不存在");
        }
        return company;
    }

    @Override
    public DistCompany resolveByStoreId(Long storeId) {
        if (storeId == null) {
            return null;
        }
        return companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "store")
            .eq(DistCompany::getStoreId, storeId)
            .last("LIMIT 1"));
    }

    @Override
    public DistCompany resolveForUser(Long userId) {
        DistUser user = userMapper.selectById(userId);
        if (user == null) {
            return null;
        }
        if (user.getCompanyId() != null) {
            return companyMapper.selectById(user.getCompanyId());
        }
        return resolveByStoreId(user.getStoreId());
    }

    private void validateCompanyType(String companyType) {
        if (!StringUtils.hasText(companyType) || !COMPANY_TYPES.contains(companyType.trim())) {
            throw new ServiceException("主体层级必须是集团、省代、市代、区县或门店");
        }
    }

    private void validateParentAndStore(DistCompanySaveDTO dto, DistCompany entity) {
        String type = dto.getCompanyType().trim();
        if ("group".equals(type) && dto.getParentId() != null) {
            throw new ServiceException("集团主体不能绑定上级主体");
        }
        // 主体资料允许先落库再补组织关系；上级主体不是工商资料保存的前置条件。
        // 用户明确填写上级时仍执行层级、状态和环路校验，避免产生错误的组织树。
        if (!"group".equals(type) && dto.getParentId() != null) {
            DistCompany parent = getRequired(dto.getParentId());
            boolean storeUnderGroup = "store".equals(type) && "group".equals(parent.getCompanyType());
            if (!storeUnderGroup && !PARENT_TYPES.get(type).equals(parent.getCompanyType())) {
                throw new ServiceException("上级主体层级不匹配");
            }
            if (!"0".equals(parent.getStatus())) {
                throw new ServiceException("上级主体已停用，不能挂接新的下级主体");
            }
            assertNoCompanyCycle(entity.getId(), parent);
        }
        if ("store".equals(type)) {
            if (dto.getStoreId() == null) {
                throw new ServiceException("门店主体必须关联门店");
            }
            DistStore store = storeMapper.selectById(dto.getStoreId());
            if (store == null) {
                throw new ServiceException("关联门店不存在");
            }
            DistCompany duplicated = companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
                .eq(DistCompany::getCompanyType, "store")
                .eq(DistCompany::getStoreId, dto.getStoreId())
                .ne(entity.getId() != null, DistCompany::getId, entity.getId())
                .last("LIMIT 1"));
            if (duplicated != null) {
                throw new ServiceException("该门店已经存在主体记录");
            }
        } else if (dto.getStoreId() != null) {
            throw new ServiceException("非门店主体不能关联门店");
        }
    }

    private void assertNoCompanyCycle(Long companyId, DistCompany parent) {
        if (companyId == null) {
            return;
        }
        DistCompany current = parent;
        int maxDepth = 10;
        while (current != null && maxDepth-- > 0) {
            if (Objects.equals(companyId, current.getId())) {
                throw new ServiceException("上级主体不能选择当前主体或其下级主体");
            }
            current = current.getParentId() == null ? null : companyMapper.selectById(current.getParentId());
        }
        if (current != null) {
            throw new ServiceException("公司主体层级超过系统允许的最大深度");
        }
    }

    private void validateUniqueIdentity(DistCompanySaveDTO dto, Long currentId) {
        assertUniqueField("统一社会信用代码", DistCompany::getUnifiedSocialCreditCode,
            dto.getUnifiedSocialCreditCode(), currentId);
        assertUniqueField("腾讯电子签企业身份 ID", DistCompany::getTencentOrganizationId,
            dto.getTencentOrganizationId(), currentId);
    }

    private void assertUniqueField(String fieldName,
                                   com.baomidou.mybatisplus.core.toolkit.support.SFunction<DistCompany, ?> column,
                                   String value, Long currentId) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        long count = companyMapper.selectCount(new LambdaQueryWrapper<DistCompany>()
            .eq(column, value.trim())
            .ne(currentId != null, DistCompany::getId, currentId));
        if (count > 0) {
            throw new ServiceException(fieldName + "已被其他公司主体使用");
        }
    }

    /**
     * 将可选的唯一标识字段统一为数据库语义：有效文本去除首尾空白，空白值保存为 NULL。
     * 不能把空白值保存为空字符串，因为 MySQL 唯一索引会限制空字符串只能出现一次。
     */
    private String normalizeNullableText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String normalizeStatus(String status) {
        String normalized = StringUtils.hasText(status) ? status.trim() : "0";
        if (!"0".equals(normalized) && !"1".equals(normalized)) {
            throw new ServiceException("主体状态只能是正常或停用");
        }
        return normalized;
    }

    private String resolveTencentStatus(DistCompany company, String requested, boolean configurationChanged) {
        if ("suspended".equals(requested)) {
            return requested;
        }
        if (!hasCompleteTencentIdentity(company)) {
            return "unconfigured";
        }
        if (!configurationChanged && "ready".equals(company.getTencentStatus())) {
            return "ready";
        }
        return "pending_verification";
    }

    private boolean hasCompleteTencentIdentity(DistCompany company) {
        return StringUtils.hasText(company.getTencentOrganizationId())
            && StringUtils.hasText(company.getTencentOrganizationName())
            && StringUtils.hasText(company.getTencentOperatorUserId())
            && StringUtils.hasText(company.getTencentSignerName())
            && StringUtils.hasText(company.getTencentSignerMobile())
            && StringUtils.hasText(company.getTencentSealId());
    }

    private void assertLocalTencentCompanyReady(DistCompany company) {
        if (!"0".equals(company.getStatus())) {
            throw new ServiceException("分公司主体已停用，不能进行腾讯电子签联机校验");
        }
        if (!hasCompleteTencentIdentity(company)) {
            throw new ServiceException("腾讯企业身份、企业名称、经办人、签署人、手机号或印章配置不完整");
        }
    }

    private void assertRequiredTemplatesReady(List<DistContractTemplate> templates) {
        Map<String, DistContractTemplate> byKey = new HashMap<>();
        for (DistContractTemplate template : templates) {
            byKey.put(template.getTemplateKey(), template);
        }
        for (String key : REQUIRED_TENCENT_TEMPLATE_KEYS) {
            DistContractTemplate template = byKey.get(key);
            if (template == null) {
                throw new ServiceException("缺少已启用的腾讯电子签合同模板：" + key);
            }
            if (!StringUtils.hasText(template.getTemplateCode())
                || !StringUtils.hasText(template.getTemplateVersion())
                || !StringUtils.hasText(template.getOrganizationRecipientId())
                || !(StringUtils.hasText(template.getPersonRecipientId())
                    || StringUtils.hasText(template.getCounterpartyOrganizationRecipientId()))) {
                throw new ServiceException("合同模板 ID、版本或企业/个人参与方 ID 配置不完整："
                    + template.getTemplateName());
            }
        }
    }

    private void updateTencentStatus(DistCompany company, String status) {
        company.setTencentStatus(status);
        company.setUpdateBy(SecurityUtils.getUsername());
        companyMapper.updateById(company);
    }

    private String tencentFingerprint(DistCompany company) {
        return String.join("\u001f",
            Objects.toString(company.getTencentOrganizationId(), ""),
            Objects.toString(company.getTencentOrganizationName(), ""),
            Objects.toString(company.getTencentOperatorUserId(), ""),
            Objects.toString(company.getTencentSignerName(), ""),
            Objects.toString(company.getTencentSignerMobile(), ""),
            Objects.toString(company.getTencentSealId(), ""));
    }

    private DistCompanyManageVO toManageVo(DistCompany company, Map<Long, String> parentNames) {
        DistCompanyManageVO vo = new DistCompanyManageVO();
        BeanUtils.copyTo(company, vo);
        vo.setMaskedLegalPersonIdCardNo(maskIdCard(company.getLegalPersonIdCardNo()));
        vo.setParentName(parentNames.getOrDefault(company.getParentId(), ""));
        return vo;
    }

    private DistCompanyOptionVO toOptionVo(DistCompany company) {
        DistCompanyOptionVO vo = new DistCompanyOptionVO();
        BeanUtils.copyTo(company, vo);
        vo.setLabel(company.getCompanyName() + "（" + companyTypeLabel(company.getCompanyType()) + "）");
        return vo;
    }

    private String companyTypeLabel(String type) {
        return switch (type) {
            case "group" -> "集团";
            case "province" -> "省代";
            case "city" -> "市代";
            case "district" -> "区县";
            case "store" -> "门店";
            default -> type == null ? "" : type;
        };
    }

    private String maskIdCard(String value) {
        if (!StringUtils.hasText(value)) return "";
        String text = value.trim();
        if (text.length() <= 8) return "******";
        return text.substring(0, 4) + "********" + text.substring(text.length() - 4);
    }

    private long normalizePage(Integer value) { return value == null || value < 1 ? 1 : value; }
    private long normalizeSize(Integer value) { return value == null || value < 1 ? 10 : Math.min(value, 100); }
}
