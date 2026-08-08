package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ruoyi.backend.config.TencentEssProperties;
import com.ruoyi.backend.entity.domain.DistAgentActivation;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.domain.DistContractTemplate;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.ContractStatus;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAgentActivationMapper;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistContractTemplateMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 代理开通状态机。合同服务只负责签署，本服务负责代理业务权限何时生效。 */
@Service
@RequiredArgsConstructor
public class AgentActivationService {
    public static final String PREPARING = "preparing";
    public static final String PENDING_SIGN = "pending_sign";
    public static final String SIGNING = "signing";
    public static final String EFFECTIVE = "effective";
    public static final String SUSPENDED = "suspended";
    public static final String EXPIRED = "expired";

    private final DistAgentActivationMapper activationMapper;
    private final DistUserMapper userMapper;
    private final DistCompanyMapper companyMapper;
    private final DistContractTemplateMapper templateMapper;
    private final TencentEssProperties tencentEssProperties;

    public boolean isAgent(DistUser user) {
        if (user == null || user.getRoleType() == null) return false;
        return user.getRoleType() == DistUserRoleType.PROVINCE_AGENT
            || user.getRoleType() == DistUserRoleType.CITY_AGENT
            || user.getRoleType() == DistUserRoleType.DISTRICT_AGENT;
    }

    public DistUser requireAgent(Long userId) {
        DistUser user = userMapper.selectById(userId);
        if (!isAgent(user)) throw new ServiceException("当前账号不是省、市或区县代理账号");
        if (Boolean.TRUE.equals(user.getStatus())) throw new ServiceException("代理账号已停用");
        return user;
    }

    public DistAgentActivation getByUserId(Long userId) {
        return activationMapper.selectOne(new LambdaQueryWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, userId).last("LIMIT 1"));
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAgentActivation ensurePreparing(Long userId) {
        DistUser user = requireAgent(userId);
        DistCompany company = validateCompanyBinding(user);
        validateTemplate(company.getCompanyType());
        DistAgentActivation activation = getByUserId(userId);
        if (activation == null) {
            activation = new DistAgentActivation();
            activation.setUserId(userId);
            activation.setCompanyId(company.getId());
            activation.setAgentLevel(company.getCompanyType());
            activation.setActivationStatus(PREPARING);
            activation.setVersion(0);
            activation.setCreateBy("agent-onboarding");
            activationMapper.insert(activation);
        } else {
            if (!Objects.equals(activation.getCompanyId(), company.getId())) {
                activation.setCompanyId(company.getId());
                activation.setAgentLevel(company.getCompanyType());
                activation.setContractRecordId(null);
                activation.setActivationStatus(PREPARING);
                activation.setFailureReason("代理绑定公司发生变化，请重新签约");
                activationMapper.updateById(activation);
            }
        }
        return activation;
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAgentActivation bindContract(Long userId, DistContractSignRecord contract) {
        DistAgentActivation activation = ensurePreparing(userId);
        if (contract == null || contract.getId() == null) throw new ServiceException("代理经营协议生成失败");
        activation.setContractRecordId(contract.getId());
        activation.setActivationStatus(contract.getContractStatus() == ContractStatus.SIGNED ? EFFECTIVE : PENDING_SIGN);
        activation.setFailureReason(null);
        if (contract.getContractStatus() == ContractStatus.SIGNED && activation.getActivatedAt() == null) {
            activation.setActivatedAt(LocalDateTime.now());
        }
        activationMapper.updateById(activation);
        return activation;
    }

    @Transactional(rollbackFor = Exception.class)
    public DistAgentActivation bindContract(Long userId, Long contractRecordId, ContractStatus contractStatus) {
        DistContractSignRecord contract = new DistContractSignRecord();
        contract.setId(contractRecordId);
        contract.setContractStatus(contractStatus);
        return bindContract(userId, contract);
    }

    /** 合同重复回调时只允许第一次把待签状态推进为生效，保证严格幂等。 */
    @Transactional(rollbackFor = Exception.class)
    public void activateByContract(DistContractSignRecord contract) {
        if (contract == null || contract.getUserId() == null || contract.getId() == null) return;
        activationMapper.update(null, new LambdaUpdateWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, contract.getUserId())
            .eq(DistAgentActivation::getContractRecordId, contract.getId())
            .in(DistAgentActivation::getActivationStatus, PREPARING, PENDING_SIGN, SIGNING)
            .set(DistAgentActivation::getActivationStatus, EFFECTIVE)
            .set(DistAgentActivation::getActivatedAt, LocalDateTime.now())
            .set(DistAgentActivation::getFailureReason, null)
            .set(DistAgentActivation::getUpdateBy, "contract-signed"));
    }

    /** 真实电子签流程创建后同步开通状态；重复进入签署页不会重复推进。 */
    @Transactional(rollbackFor = Exception.class)
    public void markSigning(Long userId, Long contractRecordId) {
        if (userId == null || contractRecordId == null) return;
        activationMapper.update(null, new LambdaUpdateWrapper<DistAgentActivation>()
            .eq(DistAgentActivation::getUserId, userId)
            .eq(DistAgentActivation::getContractRecordId, contractRecordId)
            .eq(DistAgentActivation::getActivationStatus, PENDING_SIGN)
            .set(DistAgentActivation::getActivationStatus, SIGNING)
            .set(DistAgentActivation::getFailureReason, null)
            .set(DistAgentActivation::getUpdateBy, "contract-signing"));
    }

    public DistAgentActivation requireEffective(Long userId) {
        requireAgent(userId);
        DistAgentActivation activation = getByUserId(userId);
        if (activation == null || !EFFECTIVE.equals(activation.getActivationStatus())) {
            throw new ServiceException("代理尚未完成经营协议签约，当前功能暂未开通");
        }
        return activation;
    }

    @Transactional(rollbackFor = Exception.class)
    public void suspend(Long userId, String reason) {
        DistAgentActivation activation = getByUserId(userId);
        if (activation == null) throw new ServiceException("代理开通记录不存在");
        activation.setActivationStatus(SUSPENDED);
        activation.setSuspendedAt(LocalDateTime.now());
        activation.setFailureReason(reason);
        activation.setUpdateBy("admin-suspend");
        activationMapper.updateById(activation);
    }

    public Map<String, Object> buildOnboarding(Long userId) {
        DistUser user = requireAgent(userId);
        DistCompany company = user.getCompanyId() == null ? null : companyMapper.selectById(user.getCompanyId());
        DistCompany groupCompany = findGroupCompany(company);
        DistAgentActivation activation = getByUserId(userId);
        boolean agentCompanyTencentReady = company != null && "ready".equals(company.getTencentStatus());
        boolean groupCompanyTencentReady = groupCompany != null && "ready".equals(groupCompany.getTencentStatus());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("roleType", user.getRoleType().getCode());
        result.put("companyId", company == null ? null : company.getId());
        result.put("companyName", company == null ? "" : company.getCompanyName());
        result.put("companyType", company == null ? "" : company.getCompanyType());
        result.put("companyReady", company != null && "0".equals(company.getStatus()));
        result.put("groupCompanyId", groupCompany == null ? null : groupCompany.getId());
        result.put("groupCompanyName", groupCompany == null ? "" : groupCompany.getCompanyName());
        result.put("agentCompanyTencentReady", agentCompanyTencentReady);
        result.put("groupCompanyTencentReady", groupCompanyTencentReady);
        result.put("tencentReady", agentCompanyTencentReady && groupCompanyTencentReady);
        result.put("templateReady", company != null && hasTemplate(company.getCompanyType()));
        result.put("simulationEnabled", tencentEssProperties.isSimulationEnabled());
        result.put("activationStatus", activation == null ? PREPARING : activation.getActivationStatus());
        result.put("contractRecordId", activation == null ? null : activation.getContractRecordId());
        result.put("activatedAt", activation == null ? null : activation.getActivatedAt());
        result.put("failureReason", activation == null ? null : activation.getFailureReason());
        return result;
    }

    private DistCompany findGroupCompany(DistCompany company) {
        DistCompany current = company;
        int depth = 8;
        while (current != null && !"group".equals(current.getCompanyType())
            && current.getParentId() != null && depth-- > 0) {
            current = companyMapper.selectById(current.getParentId());
        }
        return current != null && "group".equals(current.getCompanyType()) ? current : null;
    }

    private DistCompany validateCompanyBinding(DistUser user) {
        // 兼容历史代理账号：旧数据可能只保存了开通记录或区域信息，没有回写 company_id。
        // 仅在已有开通记录，或按层级/上级主体/区域名称能唯一定位时自动补绑，避免多主体时误绑定。
        if (user.getCompanyId() == null) {
            Long recoveredCompanyId = recoverCompanyBinding(user);
            if (recoveredCompanyId != null) {
                user.setCompanyId(recoveredCompanyId);
                user.setUpdateBy("agent-company-recovery");
                userMapper.updateById(user);
            }
        }
        if (user.getCompanyId() == null) throw new ServiceException("代理账号尚未绑定分公司主体，请先维护账号代表的分公司主体");
        DistCompany company = companyMapper.selectById(user.getCompanyId());
        if (company == null || !"0".equals(company.getStatus())) throw new ServiceException("代理绑定的分公司不存在或已停用");
        String expected = switch (user.getRoleType()) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> "";
        };
        if (!expected.equals(company.getCompanyType())) throw new ServiceException("代理账号层级与分公司类型不匹配");
        DistCompany root = company;
        int depth = 8;
        while (root.getParentId() != null && depth-- > 0) root = companyMapper.selectById(root.getParentId());
        if (root == null || !"group".equals(root.getCompanyType())) throw new ServiceException("代理分公司未归属集团主体");
        return company;
    }

    private Long recoverCompanyBinding(DistUser user) {
        DistAgentActivation activation = getByUserId(user.getId());
        if (activation != null && activation.getCompanyId() != null
            && companyMapper.selectById(activation.getCompanyId()) != null) {
            return activation.getCompanyId();
        }
        String companyType = switch (user.getRoleType()) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> null;
        };
        if (companyType == null) return null;

        Long parentCompanyId = null;
        if (user.getParentId() != null) {
            DistUser parent = userMapper.selectById(user.getParentId());
            parentCompanyId = parent == null ? null : parent.getCompanyId();
        }
        LambdaQueryWrapper<DistCompany> query = new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, companyType)
            .eq(DistCompany::getStatus, "0");
        if (parentCompanyId != null) query.eq(DistCompany::getParentId, parentCompanyId);
        String region = switch (companyType) {
            case "province" -> user.getProvinceName();
            case "city" -> user.getCityName();
            default -> user.getDistrictName();
        };
        if (region != null && !region.isBlank()) {
            switch (companyType) {
                case "province" -> query.eq(DistCompany::getProvinceName, region.trim());
                case "city" -> query.eq(DistCompany::getCityName, region.trim());
                default -> query.eq(DistCompany::getDistrictName, region.trim());
            }
        }
        java.util.List<DistCompany> candidates = companyMapper.selectList(query);
        // 部分旧主体只填写了 company_name，没有填写区域快照，再尝试名称精确匹配。
        if (candidates.isEmpty() && region != null && !region.isBlank()) {
            query.clear();
            query.eq(DistCompany::getCompanyType, companyType).eq(DistCompany::getStatus, "0")
                .eq(DistCompany::getCompanyName, region.trim());
            if (parentCompanyId != null) query.eq(DistCompany::getParentId, parentCompanyId);
            candidates = companyMapper.selectList(query);
        }
        return candidates.size() == 1 ? candidates.get(0).getId() : null;
    }

    private void validateTemplate(String companyType) {
        // 本地模拟签署不会调用腾讯电子签，也不需要真实模板 ID；正式环境仍必须先启用并配置对应模板。
        if (!tencentEssProperties.isSimulationEnabled() && !hasTemplate(companyType)) {
            throw new ServiceException("缺少已启用的" + companyType + "代理经营协议模板");
        }
    }

    private boolean hasTemplate(String companyType) {
        String key = companyType + "_operation";
        return templateMapper.selectCount(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getTemplateKey, key)
            .eq(DistContractTemplate::getEnabled, "1")) > 0;
    }
}
