package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.ruoyi.backend.mapper.DistContractSignRecordMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 代理开通状态机。合同服务只负责签署，本服务负责代理业务权限何时生效。 */
@Service
@RequiredArgsConstructor
public class AgentActivationService {
    public static final String PREPARING = "preparing";
    public static final String PENDING_SIGN = "pending_sign";
    public static final String SIGNING = "signing";
    /** 合同已签但首次代理尚未由原申请门店设置登录密码。 */
    public static final String PENDING_PASSWORD = "pending_password";
    public static final String EFFECTIVE = "effective";
    public static final String SUSPENDED = "suspended";
    public static final String EXPIRED = "expired";

    private final DistAgentActivationMapper activationMapper;
    private final DistUserMapper userMapper;
    private final DistCompanyMapper companyMapper;
    private final DistContractTemplateMapper templateMapper;
    private final DistContractSignRecordMapper contractMapper;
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
        DistUser user = requireAgent(userId);
        DistAgentActivation activation = getByUserId(userId);
        if (activation == null || !EFFECTIVE.equals(activation.getActivationStatus())) {
            throw new ServiceException("代理尚未完成经营协议签约，当前功能暂未开通");
        }
        if (!Objects.equals(activation.getCompanyId(), user.getCompanyId())
            || !Objects.equals(activation.getAgentLevel(), resolveAgentLevel(user))) {
            throw new ServiceException("代理主体或级别已变更，须重新签署经营协议后才能使用当前权限");
        }
        DistContractSignRecord contract = activation.getContractRecordId() == null ? null
            : contractMapper.selectById(activation.getContractRecordId());
        if (contract == null || contract.getContractStatus() != ContractStatus.SIGNED
            || !Objects.equals(contract.getUserId(), userId)
            || !Objects.equals(contract.getPartyBCompanyId(), user.getCompanyId())) {
            throw new ServiceException("代理当前主体未绑定有效经营协议，须重新签约后才能使用当前权限");
        }
        return activation;
    }

    /**
     * 代理签约后变更代表主体、代理级别或行政区域时，旧合同仍保留为历史法律证据，
     * 但绝不能继续为新主体或新区域提供业务权限。由账号维护链路显式调用此方法，
     * 将当前开通记录退回待签状态，要求按照新的业务边界重新生成经营协议。
     */
    @Transactional(rollbackFor = Exception.class)
    public void invalidateForBindingChange(DistUser before, DistUser after) {
        if ((before == null || !isAgent(before)) && (after == null || !isAgent(after))) {
            return;
        }
        if (!hasMaterialBindingChange(before, after) || after == null || after.getId() == null) {
            return;
        }
        DistAgentActivation activation = getByUserId(after.getId());
        if (activation == null) {
            return;
        }
        activation.setCompanyId(after.getCompanyId());
        activation.setAgentLevel(resolveAgentLevel(after));
        // 历史合同记录不删除，解除引用仅用于阻断它继续激活新的主体或区域。
        activation.setContractRecordId(null);
        activation.setActivationStatus(PREPARING);
        activation.setActivatedAt(null);
        activation.setFailureReason("代理主体、级别或行政区域已变更，请重新签署经营协议");
        activation.setUpdateBy("agent-binding-changed");
        activationMapper.updateById(activation);
    }

    private boolean hasMaterialBindingChange(DistUser before, DistUser after) {
        if (before == null || after == null) {
            return true;
        }
        return !Objects.equals(before.getCompanyId(), after.getCompanyId())
            || before.getRoleType() != after.getRoleType()
            || !Objects.equals(before.getProvinceName(), after.getProvinceName())
            || !Objects.equals(before.getCityName(), after.getCityName())
            || !Objects.equals(before.getDistrictName(), after.getDistrictName());
    }

    private String resolveAgentLevel(DistUser user) {
        if (user == null || user.getRoleType() == null) {
            return null;
        }
        return switch (user.getRoleType()) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> null;
        };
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
        // 组织链完整性用于展示和后续组织维护；账号登录、建号及协议发起只需要
        // 当前账号绑定了正确级别的有效主体。缺少同地区上级代理时，协议仍可先发起，
        // 待上级建立后再由区域组织服务自动重绑。
        DistCompany organizationGroupCompany = findGroupCompany(company);
        DistCompany groupCompany = organizationGroupCompany == null ? findGroupRootCompany() : organizationGroupCompany;
        DistAgentActivation activation = getByUserId(userId);
        boolean agentCompanyTencentReady = company != null && "ready".equals(company.getTencentStatus());
        boolean groupCompanyTencentReady = groupCompany != null && "ready".equals(groupCompany.getTencentStatus());
        boolean simulationEnabled = tencentEssProperties.isSimulationEnabled();
        // 账号绑定和组织链完整是两个独立状态。组织链暂缺上级时仍允许登录和发起
        // 经营协议，organizationChainReady 只作为待补齐的提示状态返回。
        boolean companyBindingReady = isCompanyBindingReady(user, company);
        boolean organizationChainReady = companyBindingReady && organizationGroupCompany != null;
        DistUser parent = user.getParentId() == null ? null : userMapper.selectById(user.getParentId());
        boolean parentFallback = companyBindingReady && !organizationChainReady
            && (parent == null || parent.getRoleType() == DistUserRoleType.ADMIN);
        // 旧客户端仍使用 companyReady 作为账号是否可继续开通的判断，不能让缺少上级
        // 代理把登录和协议入口误判为不可用；完整组织链通过独立字段返回。
        boolean companyReady = companyBindingReady;
        boolean templateReady = company != null && hasTemplate(company.getCompanyType());
        boolean tencentReady = agentCompanyTencentReady && groupCompanyTencentReady;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("roleType", user.getRoleType().getCode());
        result.put("companyId", company == null ? null : company.getId());
        result.put("companyName", company == null ? "" : company.getCompanyName());
        result.put("companyType", company == null ? "" : company.getCompanyType());
        result.put("companyBindingReady", companyBindingReady);
        result.put("organizationChainReady", organizationChainReady);
        result.put("parentUserId", parent == null ? null : parent.getId());
        result.put("parentUserName", parent == null ? "" : Objects.toString(parent.getRealName(), parent.getUsername()));
        result.put("parentRoleName", parent == null || parent.getRoleType() == null ? "" : parent.getRoleType().getMessage());
        result.put("parentSource", parent != null && parent.getRoleType() == DistUserRoleType.ADMIN ? "group_company" : "regional_agent");
        result.put("parentFallback", parentFallback);
        result.put("rebindPending", parentFallback);
        result.put("companyReady", companyReady);
        result.put("groupCompanyId", groupCompany == null ? null : groupCompany.getId());
        result.put("groupCompanyName", groupCompany == null ? "" : groupCompany.getCompanyName());
        result.put("agentCompanyTencentReady", agentCompanyTencentReady);
        result.put("groupCompanyTencentReady", groupCompanyTencentReady);
        result.put("tencentReady", tencentReady);
        result.put("templateReady", templateReady);
        result.put("simulationEnabled", simulationEnabled);
        // 模拟模式只验证本系统的组织、账号和合同场景，不伪造腾讯企业身份、印章或 RecipientId。
        result.put("signingReady", companyBindingReady && groupCompany != null
            && templateReady && (simulationEnabled || tencentReady));
        // TODO(切换真实腾讯电子签): 生产环境必须关闭 simulationEnabled，并继续要求集团和代理公司均通过腾讯联机校验。
        result.put("activationStatus", activation == null ? PREPARING : activation.getActivationStatus());
        result.put("contractRecordId", activation == null ? null : activation.getContractRecordId());
        result.put("activatedAt", activation == null ? null : activation.getActivatedAt());
        result.put("failureReason", activation == null ? null : activation.getFailureReason());
        return result;
    }

    private DistCompany findGroupCompany(DistCompany company) {
        String[] expectedChain = company == null ? new String[0] : switch (company.getCompanyType()) {
            case "province" -> new String[]{"province", "group"};
            case "city" -> new String[]{"city", "province", "group"};
            case "district" -> new String[]{"district", "city", "province", "group"};
            default -> new String[0];
        };
        DistCompany current = company;
        for (int index = 0; index < expectedChain.length; index++) {
            // 经营协议只接受固定的集团、省、市、区县层级，不能以“最终能找到集团”替代逐级归属校验。
            if (current == null || !"0".equals(current.getStatus())
                || !expectedChain[index].equals(current.getCompanyType())) return null;
            if (index == expectedChain.length - 1) return current;
            if (current.getParentId() == null) return null;
            current = companyMapper.selectById(current.getParentId());
        }
        return null;
    }

    /**
     * 协议甲方和电子签企业身份允许使用集团根主体兜底，不要求省、市、区县主体
     * 的 parent_id 已经全部补齐。严格链路状态仍由 {@link #findGroupCompany(DistCompany)}
     * 负责判断，避免把“可发起协议”和“组织链已完善”混成一个状态。
     */
    private DistCompany findGroupRootCompany() {
        return companyMapper.selectOne(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getCompanyType, "group")
            .eq(DistCompany::getStatus, "0")
            .isNull(DistCompany::getParentId)
            .orderByAsc(DistCompany::getId)
            .last("LIMIT 1"), false);
    }

    /**
     * 查询后台代理开通向导。
     *
     * <p>向导以代理用户为主表，而不是以开通记录为主表。这样尚未生成开通记录的新代理也能出现在列表中，
     * 管理员可以直接发起签约，不需要先手工调用开通接口。关联公司、合同及状态的聚合属于代理开通业务，
     * 统一放在服务层，避免控制器跨层访问多个 Mapper。</p>
     */
    public Page<Map<String, Object>> listActivationPage(Integer pageNum, Integer pageSize,
                                                         String status, String agentLevel) {
        long current = pageNum == null ? 1 : Math.max(pageNum, 1);
        long size = pageSize == null ? 10 : Math.max(1, Math.min(pageSize, 100));
        List<DistUserRoleType> roles = resolveAgentRoles(agentLevel);
        List<Map<String, Object>> rows = userMapper.selectList(new LambdaQueryWrapper<DistUser>()
                .in(DistUser::getRoleType, roles)
                .orderByDesc(DistUser::getId)).stream()
            .map(user -> toActivationRow(user, getByUserId(user.getId())))
            .filter(row -> status == null || status.isBlank()
                || status.equals(Objects.toString(row.get("activationStatus"), "")))
            .toList();
        long offset = (current - 1) * size;
        List<Map<String, Object>> records = offset >= rows.size() ? List.of()
            : rows.subList((int) offset, (int) Math.min(offset + size, rows.size()));
        Page<Map<String, Object>> result = new Page<>(current, size, rows.size());
        result.setRecords(records);
        return result;
    }

    private List<DistUserRoleType> resolveAgentRoles(String agentLevel) {
        return switch (Objects.toString(agentLevel, "")) {
            case "province" -> List.of(DistUserRoleType.PROVINCE_AGENT);
            case "city" -> List.of(DistUserRoleType.CITY_AGENT);
            case "district" -> List.of(DistUserRoleType.DISTRICT_AGENT);
            default -> List.of(DistUserRoleType.PROVINCE_AGENT, DistUserRoleType.CITY_AGENT,
                DistUserRoleType.DISTRICT_AGENT);
        };
    }

    private Map<String, Object> toActivationRow(DistUser user, DistAgentActivation activation) {
        Long companyId = activation == null ? user.getCompanyId() : activation.getCompanyId();
        DistCompany company = companyId == null ? null : companyMapper.selectById(companyId);
        Long contractRecordId = activation == null ? null : activation.getContractRecordId();
        DistContractSignRecord contract = contractRecordId == null ? null : contractMapper.selectById(contractRecordId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", activation == null ? null : activation.getId());
        row.put("userId", user.getId());
        row.put("userName", Objects.toString(user.getRealName(), user.getUsername()));
        row.put("phone", Objects.toString(user.getPhone(), ""));
        row.put("companyId", companyId);
        row.put("companyName", company == null ? "" : company.getCompanyName());
        row.put("agentLevel", activation == null ? roleLevel(user) : activation.getAgentLevel());
        row.put("activationStatus", activation == null ? PREPARING : activation.getActivationStatus());
        row.put("companyTencentStatus", company == null ? "" : company.getTencentStatus());
        row.put("contractRecordId", contractRecordId);
        row.put("contractNo", contract == null ? "" : contract.getContractNo());
        row.put("contractStatus", contract == null || contract.getContractStatus() == null
            ? "" : contract.getContractStatus().getCode());
        row.put("contractStatusText", contract == null || contract.getContractStatus() == null
            ? "-" : ContractDisplayText.contractStatus(contract.getContractStatus()));
        row.put("activatedAt", activation == null ? null : activation.getActivatedAt());
        row.put("failureReason", activation == null ? null : activation.getFailureReason());
        return row;
    }

    private String roleLevel(DistUser user) {
        if (user.getRoleType() == null) return "";
        return switch (user.getRoleType()) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> "";
        };
    }

    private boolean isCompanyBindingReady(DistUser user, DistCompany company) {
        return company != null
            && "0".equals(company.getStatus())
            && Objects.equals(expectedCompanyType(user.getRoleType()), company.getCompanyType());
    }

    private DistCompany validateCompanyBinding(DistUser user) {
        if (user.getCompanyId() == null) throw new ServiceException("代理账号尚未绑定分公司主体");
        DistCompany company = companyMapper.selectById(user.getCompanyId());
        if (company == null || !"0".equals(company.getStatus())) throw new ServiceException("代理绑定的分公司不存在或已停用");
        String expected = expectedCompanyType(user.getRoleType());
        if (!expected.equals(company.getCompanyType())) throw new ServiceException("代理账号层级与分公司类型不匹配");
        return company;
    }

    private String expectedCompanyType(DistUserRoleType roleType) {
        return switch (roleType) {
            case PROVINCE_AGENT -> "province";
            case CITY_AGENT -> "city";
            case DISTRICT_AGENT -> "district";
            default -> "";
        };
    }

    private void validateTemplate(String companyType) {
        if (!hasTemplate(companyType)) throw new ServiceException("缺少已启用的" + companyType + "代理经营协议模板");
    }

    private boolean hasTemplate(String companyType) {
        String key = companyType + "_operation";
        return templateMapper.selectCount(new LambdaQueryWrapper<DistContractTemplate>()
            .eq(DistContractTemplate::getTemplateKey, key)
            .eq(DistContractTemplate::getProviderCode, "tencent_ess")
            .eq(DistContractTemplate::getEnabled, "1")) > 0;
    }
}
