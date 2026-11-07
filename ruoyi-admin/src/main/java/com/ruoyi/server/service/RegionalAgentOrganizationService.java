package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.server.entity.domain.DistCompany;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.enums.DistUserLevel;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistCompanyMapper;
import com.ruoyi.server.mapper.DistStoreMapper;
import com.ruoyi.server.mapper.DistUserMapper;
import com.ruoyi.server.service.impl.DistUserChangeLogService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 区域代理主体和账号上下级关系的唯一计算入口。
 *
 * <p>主体关系和账号关系允许先挂集团根节点，待同地区的省代、市代建立后再自动替换为真实上级。
 * 这样账号创建不再依赖组织链已经完整，同时最终组织树仍会按行政区域保持一致。</p>
 */
@Service
public class RegionalAgentOrganizationService {

    public static final String GROUP_COMPANY = "group";
    public static final String PROVINCE_COMPANY = "province";
    public static final String CITY_COMPANY = "city";
    public static final String DISTRICT_COMPANY = "district";
    public static final String REGIONAL_AGENT = "regional_agent";
    public static final String GROUP_COMPANY_SOURCE = "group_company";
    public static final String RESOLVED = "resolved";
    public static final String COMPANY_MISSING = "company_missing";
    public static final String ACCOUNT_MISSING = "account_missing";
    public static final String PENDING_ACTIVATION = "pending_activation";
    public static final String DATA_CONFLICT = "data_conflict";

    private final DistCompanyMapper companyMapper;
    private final DistStoreMapper storeMapper;
    private final DistUserMapper userMapper;
    private final IDistUserService userService;
    private final DistUserChangeLogService changeLogService;

    /**
     * 区域组织服务和分销账号服务在运行时会互相调用：账号变更后需要重算区域代理上级，
     * 区域代理重算完成后又要刷新账号组织闭包。用户服务只在刷新方法执行时才真正使用，
     * 因此通过懒代理延迟解析该依赖，避免应用启动阶段沿着双方构造器形成循环依赖。
     * 保留原有四参数构造器签名，便于现有单元测试和手工组装代码继续使用。
     */
    public RegionalAgentOrganizationService(DistCompanyMapper companyMapper,
                                             DistUserMapper userMapper,
                                             @Lazy IDistUserService userService,
                                             DistUserChangeLogService changeLogService) {
        this(companyMapper, null, userMapper, userService, changeLogService);
    }

    /**
     * 生产环境构造器。门店重绑需要读取门店档案的结构化行政区域，因此单独注入门店 Mapper；
     * 保留上面的四参数构造器兼容已有单元测试和手工组装代码。
     */
    @Autowired
    public RegionalAgentOrganizationService(DistCompanyMapper companyMapper,
                                             DistStoreMapper storeMapper,
                                             DistUserMapper userMapper,
                                             @Lazy IDistUserService userService,
                                             DistUserChangeLogService changeLogService) {
        this.companyMapper = companyMapper;
        this.storeMapper = storeMapper;
        this.userMapper = userMapper;
        this.userService = userService;
        this.changeLogService = changeLogService;
    }

    /**
     * 上级解析结果，供审核选项、建号返回值和最终校验共用。
     *
     * <p>parent/source 保留原有“真实写入 parent_id 的父账号”语义，避免影响权限闭包和历史调用方；
     * expectedParent 单独表达业务上的直属层级。区代缺少市代时，expectedParent 是市级占位节点，
     * parent 则可能是临时承接的省代或集团管理员，两者不能再混为同一概念。</p>
     */
    public static final class ParentResolution {
        private final DistUser parent;
        private final String source;
        private final boolean fallback;
        private final ParentNode expectedParent;
        private final ParentNode actualParent;
        private final String resolutionState;
        private final List<ParentNode> organizationChain;

        public ParentResolution(DistUser parent, String source, boolean fallback) {
            this(parent, source, fallback, null, parent == null ? null : ParentNode.fromUser(parent, RESOLVED),
                parent == null ? ACCOUNT_MISSING : RESOLVED, List.of());
        }

        public ParentResolution(DistUser parent, String source, boolean fallback,
                                ParentNode expectedParent, ParentNode actualParent,
                                String resolutionState, List<ParentNode> organizationChain) {
            this.parent = parent;
            this.source = source;
            this.fallback = fallback;
            this.expectedParent = expectedParent;
            this.actualParent = actualParent;
            this.resolutionState = resolutionState;
            this.organizationChain = organizationChain == null ? List.of() : List.copyOf(organizationChain);
        }

        public DistUser getParent() {
            return parent;
        }

        public String getSource() {
            return source;
        }

        public boolean isFallback() {
            return fallback;
        }

        public ParentNode getExpectedParent() {
            return expectedParent;
        }

        public ParentNode getActualParent() {
            return actualParent;
        }

        public String getResolutionState() {
            return resolutionState;
        }

        public List<ParentNode> getOrganizationChain() {
            return organizationChain;
        }

        /** 写库前必须调用；展示接口可以保留缺级状态，但不能在冲突状态下继续创建或审批。 */
        public DistUser requireActualParent() {
            if (DATA_CONFLICT.equals(resolutionState)) {
                throw new ServiceException("直属上级区域存在重复主体或代理账号，请先完成数据核对");
            }
            if (parent == null) {
                throw new ServiceException("请先配置可用的集团主公司账号");
            }
            return parent;
        }
    }

    /**
     * 组织链节点只承载数据库原始字段。具体的“未创建”“待签约”等展示文案由前端根据 state 转换，
     * 避免后端返回拼接后的界面字符串。
     */
    public static final class ParentNode {
        private final String level;
        private final String roleType;
        private final String provinceName;
        private final String cityName;
        private final String districtName;
        private final Long companyId;
        private final String companyName;
        private final String companyStatus;
        private final Long userId;
        private final String username;
        private final String realName;
        private final Boolean userStatus;
        private final String jobStatus;
        private final String state;

        private ParentNode(String level, String roleType, String provinceName, String cityName,
                           String districtName, DistCompany company, DistUser user, String state) {
            this.level = level;
            this.roleType = roleType;
            this.provinceName = provinceName;
            this.cityName = cityName;
            this.districtName = districtName;
            this.companyId = company == null ? null : company.getId();
            this.companyName = company == null ? null : company.getCompanyName();
            this.companyStatus = company == null ? null : company.getStatus();
            this.userId = user == null ? null : user.getId();
            this.username = user == null ? null : user.getUsername();
            this.realName = user == null ? null : user.getRealName();
            this.userStatus = user == null ? null : user.getStatus();
            this.jobStatus = user == null ? null : user.getJobStatus();
            this.state = state;
        }

        private static ParentNode fromUser(DistUser user, String state) {
            String level = user == null || user.getRoleType() == null ? null : switch (user.getRoleType()) {
                case PROVINCE_AGENT -> PROVINCE_COMPANY;
                case CITY_AGENT -> CITY_COMPANY;
                case DISTRICT_AGENT -> DISTRICT_COMPANY;
                case ADMIN -> GROUP_COMPANY;
                default -> null;
            };
            return new ParentNode(level, user == null || user.getRoleType() == null ? null : user.getRoleType().getCode(),
                user == null ? null : user.getProvinceName(), user == null ? null : user.getCityName(),
                user == null ? null : user.getDistrictName(), null, user, state);
        }

        public String getLevel() { return level; }
        public String getRoleType() { return roleType; }
        public String getProvinceName() { return provinceName; }
        public String getCityName() { return cityName; }
        public String getDistrictName() { return districtName; }
        public Long getCompanyId() { return companyId; }
        public String getCompanyName() { return companyName; }
        public String getCompanyStatus() { return companyStatus; }
        public Long getUserId() { return userId; }
        public String getUsername() { return username; }
        public String getRealName() { return realName; }
        public Boolean getUserStatus() { return userStatus; }
        public String getJobStatus() { return jobStatus; }
        public String getState() { return state; }
    }

    /**
     * 集团根主体及管理员的配置状态。审核页需要区分“主体不存在”和“主体存在但管理员未绑定”，
     * 不能把所有异常都折叠成一个无法执行的上级代理提示。
     */
    public Map<String, Object> groupAdminStatus() {
        List<DistCompany> companies = companyMapper.selectList(null);
        List<DistCompany> roots = companies.stream().filter(this::isGroupRoot).toList();
        Map<String, Object> result = new HashMap<>();
        if (roots.isEmpty()) {
            result.put("code", "group_missing");
            result.put("message", "尚未配置启用的集团根主体");
            return result;
        }
        if (roots.size() > 1) {
            result.put("code", "group_multiple");
            result.put("message", "存在多个集团根主体，请先完成基础数据核对");
            return result;
        }
        DistCompany root = roots.get(0);
        List<DistUser> admins = userMapper.selectList(null).stream()
            .filter(user -> user != null && user.getRoleType() == DistUserRoleType.ADMIN
                && Objects.equals(root.getId(), user.getCompanyId()))
            .toList();
        if (admins.stream().anyMatch(this::isActiveUser)) {
            result.put("code", "ready");
            result.put("message", "集团主体和管理员配置完整");
            result.put("companyId", root.getId());
            result.put("companyName", root.getCompanyName());
            return result;
        }
        result.put("code", admins.isEmpty() ? "group_admin_missing" : "group_admin_disabled");
        result.put("message", admins.isEmpty() ? "集团管理员未绑定集团主体" : "集团管理员未启用或已离岗");
        result.put("companyId", root.getId());
        result.put("companyName", root.getCompanyName());
        return result;
    }

    /** 按申请区域同时解析业务直属上级和真实 parent_id 承接账号。 */
    public ParentResolution resolveParent(DistCompany company, String targetLevel,
                                           String provinceName, String cityName,
                                           String districtName, Long excludedUserId) {
        if (company == null) {
            throw new ServiceException("分公司主体不存在");
        }
        List<DistCompany> companies = companyMapper.selectList(null);
        List<DistUser> users = userMapper.selectList(null);
        return resolveParentFromData(company, targetLevel, provinceName, cityName, districtName,
            companies, users, excludedUserId);
    }

    /**
     * 主体或代理账号变化后，按区域重新计算所有代理的主体父链和账号父链。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> refreshRegionalAgentParents() {
        // 事务内锁定主体和代理账号快照，避免新增上级与重绑同时执行时读取到不一致的父链。
        List<DistCompany> companies = companyMapper.selectList(new LambdaQueryWrapper<DistCompany>().last("FOR UPDATE"));
        List<DistUser> users = userMapper.selectList(new LambdaQueryWrapper<DistUser>().last("FOR UPDATE"));
        Map<Long, DistCompany> companyMap = new HashMap<>();
        companies.stream().filter(item -> item.getId() != null).forEach(item -> companyMap.put(item.getId(), item));

        Map<Long, Long> desiredCompanyParents = new HashMap<>();
        int companyChanges = 0;
        int agentChanges = 0;
        for (DistCompany company : companies) {
            if (!isRegionalCompany(company)) {
                continue;
            }
            DistCompany parent = findParentCompany(company, companies);
            desiredCompanyParents.put(company.getId(), parent == null ? null : parent.getId());
            if (!Objects.equals(company.getParentId(), desiredCompanyParents.get(company.getId()))) {
                company.setParentId(desiredCompanyParents.get(company.getId()));
                company.setUpdateBy(SecurityUtils.getUsername());
                companyMapper.updateById(company);
                companyChanges++;
            }
        }

        List<DistUser> agents = users.stream().filter(this::isRegionalAgent).toList();
        for (DistUser agent : agents) {
            DistCompany company = companyMap.get(agent.getCompanyId());
            if (company == null) {
                continue;
            }
            ParentResolution resolution = resolveParentFromLoaded(agent, company, companies, users);
            if (DATA_CONFLICT.equals(resolution.getResolutionState())) {
                throw new ServiceException("同一行政区域存在多个有效直属上级主体或账号，请先完成数据核对");
            }
            Long parentId = resolution.getParent() == null ? null : resolution.getParent().getId();
            if (!Objects.equals(agent.getParentId(), parentId)) {
                DistUser before = copy(agent);
                agent.setParentId(parentId);
                agent.setLastTransferTime(new java.util.Date());
                agent.setUpdateBy(SecurityUtils.getUsername());
                userMapper.updateById(agent);
                agentChanges++;
                String reason = resolution.getParent() == null
                    ? "缺少可用集团管理员，已清理无效上级关系"
                    : "按行政区域调整上级为" + displayName(resolution.getParent());
                String detail = resolution.getParent() == null
                    ? "缺少可用集团管理员，等待管理员配置后重新绑定"
                    : (resolution.isFallback()
                        ? "业务直属上级尚未启用，当前由" + displayName(resolution.getParent()) + "临时承接"
                        : "同地区直属上级代理已就绪");
                changeLogService.record(agent.getId(), "REGIONAL_PARENT_REBIND", "区域代理上级自动调整",
                    before, agent, reason, detail);
            }
        }
        StoreRebindResult storeResult = rebindStoreParents(companies, users);
        // 统一重建闭包表和门店归属，确保 parent_id 变化立即反映到权限和门店代理字段。
        userService.refreshOrganizationRelations();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("companyChanges", companyChanges);
        result.put("agentChanges", agentChanges);
        result.put("storeChanges", storeResult.changed());
        result.put("unresolvedStoreCount", storeResult.unresolved());
        result.put("organizationRelationsRefreshed", true);
        result.put("refreshedAt", java.time.LocalDateTime.now());
        return result;
    }

    /**
     * 按门店档案区域补齐门店账号的直属代理。
     *
     * <p>门店账号可能在区域代理尚未建立时先挂集团管理员，或者历史数据中没有上级。
     * 这里以门店档案的省、市、区县为唯一匹配依据，按区代、市代、省代的顺序选择最近有效代理，
     * 缺级时允许跳级到更高层；区域资料不完整时保留原关系并计入未处理数量，避免猜测归属。</p>
     */
    private StoreRebindResult rebindStoreParents(List<DistCompany> companies, List<DistUser> users) {
        if (storeMapper == null) {
            return new StoreRebindResult(0, 0);
        }
        List<DistStore> stores = storeMapper.selectList(new LambdaQueryWrapper<DistStore>().last("FOR UPDATE"));
        Map<Long, DistStore> storeMap = stores.stream().filter(item -> item.getId() != null)
            .collect(java.util.stream.Collectors.toMap(DistStore::getId, item -> item, (left, right) -> left));
        int changed = 0;
        int unresolved = 0;
        for (DistUser storeUser : users) {
            if (storeUser.getLevel() != DistUserLevel.STORE) {
                continue;
            }
            // 未绑定门店档案时没有可信区域来源，不能沿用当前父链推断；保留现状并显式计入待处理。
            if (storeUser.getStoreId() == null) {
                unresolved++;
                continue;
            }
            DistStore store = storeMap.get(storeUser.getStoreId());
            if (store == null || !hasCompleteStoreRegion(store)) {
                unresolved++;
                continue;
            }
            DistUser selectedParent = users.stream()
                .filter(user -> Objects.equals(user.getId(), storeUser.getParentId()))
                .findFirst().orElse(null);
            // 已绑定的有效代理是人工明确选择的归属；仅在缺少有效代理时按地区自动补链。
            if (isRegionalAgent(selectedParent)) {
                continue;
            }
            ParentResolution resolution = resolveStoreParent(store, companies, users, storeUser.getId());
            Long desiredParentId = resolution.getParent() == null ? null : resolution.getParent().getId();
            if (!Objects.equals(storeUser.getParentId(), desiredParentId)) {
                DistUser before = copy(storeUser);
                storeUser.setParentId(desiredParentId);
                storeUser.setLastTransferTime(new java.util.Date());
                storeUser.setUpdateBy(SecurityUtils.getUsername());
                userMapper.updateById(storeUser);
                changed++;
                String reason = resolution.getParent() == null
                    ? "门店区域未找到可用上级，已清理无效上级关系"
                    : "按门店行政区域调整上级为" + displayName(resolution.getParent());
                String detail = resolution.isFallback()
                    ? "缺少同地区区域代理，暂挂集团主公司"
                    : "门店按最近有效区域代理自动补链";
                changeLogService.record(storeUser.getId(), "STORE_PARENT_REBIND", "门店账号上级自动调整",
                    before, storeUser, reason, detail);
            }
        }
        return new StoreRebindResult(changed, unresolved);
    }

    private ParentResolution resolveStoreParent(DistStore store, List<DistCompany> companies,
                                                 List<DistUser> users, Long excludedUserId) {
        List<DistUserRoleType> roles = List.of(DistUserRoleType.DISTRICT_AGENT,
            DistUserRoleType.CITY_AGENT, DistUserRoleType.PROVINCE_AGENT);
        for (DistUserRoleType role : roles) {
            List<DistUser> matches = users.stream()
                .filter(user -> !Objects.equals(user.getId(), excludedUserId))
                .filter(this::isActiveUser)
                .filter(user -> user.getRoleType() == role)
                .filter(user -> {
                    DistCompany company = companies.stream()
                        .filter(item -> Objects.equals(item.getId(), user.getCompanyId()))
                        .findFirst().orElse(null);
                    return company != null && isActiveCompany(company)
                        && matchesStoreRegion(store, company, role)
                        && hasActiveCompany(user, companies, role);
                })
                .toList();
            if (matches.size() > 1) {
                throw new ServiceException("同一门店行政区域存在多个有效上级代理，请先完成账号核对");
            }
            if (!matches.isEmpty()) {
                return new ParentResolution(matches.get(0), REGIONAL_AGENT, false);
            }
        }
        DistUser groupAdmin = findGroupAdmin(companies, users, excludedUserId);
        return new ParentResolution(groupAdmin, GROUP_COMPANY_SOURCE, true);
    }

    private boolean matchesStoreRegion(DistStore store, DistCompany company, DistUserRoleType role) {
        if (!same(store.getProvinceName(), company.getProvinceName())) return false;
        if (role == DistUserRoleType.PROVINCE_AGENT) return true;
        if (!same(store.getCityName(), company.getCityName())) return false;
        return role == DistUserRoleType.CITY_AGENT || same(store.getDistrictName(), company.getDistrictName());
    }

    private boolean hasCompleteStoreRegion(DistStore store) {
        return store != null && hasText(store.getProvinceName())
            && hasText(store.getCityName()) && hasText(store.getDistrictName());
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private record StoreRebindResult(int changed, int unresolved) {
    }

    private ParentResolution resolveParentFromLoaded(DistUser agent, DistCompany company,
                                                      List<DistCompany> companies, List<DistUser> users) {
        return resolveParentFromData(company, roleLevel(agent.getRoleType()), company.getProvinceName(),
            company.getCityName(), company.getDistrictName(), companies, users, agent.getId());
    }

    private ParentResolution resolveParentFromData(DistCompany company, String targetLevel,
                                                   String provinceName, String cityName, String districtName,
                                                   List<DistCompany> companies, List<DistUser> users,
                                                   Long excludedUserId) {
        String expectedLevel = expectedParentLevel(targetLevel);
        Candidate expected = analyzeCandidate(expectedLevel, provinceName, cityName, districtName,
            companies, users, excludedUserId);
        List<ParentNode> chain = buildOrganizationChain(company, targetLevel, provinceName, cityName,
            districtName, companies, users, excludedUserId);

        if (DATA_CONFLICT.equals(expected.state())) {
            return new ParentResolution(null, REGIONAL_AGENT, true, expected.node(), null,
                DATA_CONFLICT, chain);
        }
        if (RESOLVED.equals(expected.state())) {
            String source = expected.user().getRoleType() == DistUserRoleType.ADMIN
                ? GROUP_COMPANY_SOURCE : REGIONAL_AGENT;
            return new ParentResolution(expected.user(), source, false, expected.node(), expected.node(),
                RESOLVED, chain);
        }

        Candidate fallbackCandidate = null;
        if (DISTRICT_COMPANY.equals(targetLevel)) {
            fallbackCandidate = analyzeCandidate(PROVINCE_COMPANY, provinceName, cityName, districtName,
                companies, users, excludedUserId);
            if (DATA_CONFLICT.equals(fallbackCandidate.state())) {
                return new ParentResolution(null, REGIONAL_AGENT, true, expected.node(), null,
                    DATA_CONFLICT, chain);
            }
        }
        if (fallbackCandidate == null || !RESOLVED.equals(fallbackCandidate.state())) {
            fallbackCandidate = analyzeCandidate(GROUP_COMPANY, provinceName, cityName, districtName,
                companies, users, excludedUserId);
            if (DATA_CONFLICT.equals(fallbackCandidate.state())) {
                return new ParentResolution(null, GROUP_COMPANY_SOURCE, true, expected.node(), null,
                    DATA_CONFLICT, chain);
            }
        }
        DistUser actual = RESOLVED.equals(fallbackCandidate.state()) ? fallbackCandidate.user() : null;
        ParentNode actualNode = actual == null ? null : fallbackCandidate.node();
        String source = actual != null && actual.getRoleType() == DistUserRoleType.ADMIN
            ? GROUP_COMPANY_SOURCE : REGIONAL_AGENT;
        return new ParentResolution(actual, source, true, expected.node(), actualNode,
            expected.state(), chain);
    }

    private String expectedParentLevel(String targetLevel) {
        if (DISTRICT_COMPANY.equals(targetLevel)) return CITY_COMPANY;
        if (CITY_COMPANY.equals(targetLevel)) return PROVINCE_COMPANY;
        return GROUP_COMPANY;
    }

    /**
     * 分析指定区域层级的主体和账号状态。有效账号才可作为真实 parent_id；待签约、停用或离岗账号
     * 只用于向审核端说明为什么当前仍需要临时承接，绝不能参与权限闭包。
     */
    private Candidate analyzeCandidate(String level, String provinceName, String cityName, String districtName,
                                       List<DistCompany> companies, List<DistUser> users, Long excludedUserId) {
        DistUserRoleType role = roleForCompanyLevel(level);
        List<DistCompany> matchingCompanies = companies.stream()
            .filter(this::isActiveCompany)
            .filter(item -> Objects.equals(level, item.getCompanyType()))
            .filter(item -> matchesLevelRegion(level, provinceName, cityName, districtName, item))
            .toList();
        if (matchingCompanies.isEmpty()) {
            return new Candidate(null, null, new ParentNode(level, role.getCode(), provinceName,
                cityName, districtName, null, null, COMPANY_MISSING), COMPANY_MISSING);
        }
        if (matchingCompanies.size() > 1) {
            return new Candidate(null, null, new ParentNode(level, role.getCode(), provinceName,
                cityName, districtName, null, null, DATA_CONFLICT), DATA_CONFLICT);
        }
        DistCompany matchedCompany = matchingCompanies.get(0);
        List<DistUser> candidates = users.stream()
            .filter(user -> !Objects.equals(user.getId(), excludedUserId))
            .filter(user -> user.getRoleType() == role)
            .filter(user -> Objects.equals(user.getCompanyId(), matchedCompany.getId()))
            .toList();
        List<DistUser> active = candidates.stream().filter(this::isActiveUser).toList();
        if (active.size() > 1) {
            return new Candidate(matchedCompany, null, new ParentNode(level, role.getCode(), provinceName,
                cityName, districtName, matchedCompany, null, DATA_CONFLICT), DATA_CONFLICT);
        }
        if (active.size() == 1) {
            DistUser user = active.get(0);
            return new Candidate(matchedCompany, user, new ParentNode(level, role.getCode(), provinceName,
                cityName, districtName, matchedCompany, user, RESOLVED), RESOLVED);
        }
        DistUser pending = candidates.stream().min(Comparator.comparing(DistUser::getId,
            Comparator.nullsLast(Long::compareTo))).orElse(null);
        String state = pending == null ? ACCOUNT_MISSING : PENDING_ACTIVATION;
        return new Candidate(matchedCompany, pending, new ParentNode(level, role.getCode(), provinceName,
            cityName, districtName, matchedCompany, pending, state), state);
    }

    private List<ParentNode> buildOrganizationChain(DistCompany currentCompany, String targetLevel,
                                                     String provinceName, String cityName, String districtName,
                                                     List<DistCompany> companies, List<DistUser> users,
                                                     Long excludedUserId) {
        List<ParentNode> chain = new ArrayList<>();
        chain.add(analyzeCandidate(GROUP_COMPANY, provinceName, cityName, districtName,
            companies, users, excludedUserId).node());
        if (CITY_COMPANY.equals(targetLevel) || DISTRICT_COMPANY.equals(targetLevel)) {
            chain.add(analyzeCandidate(PROVINCE_COMPANY, provinceName, cityName, districtName,
                companies, users, excludedUserId).node());
        }
        if (DISTRICT_COMPANY.equals(targetLevel)) {
            chain.add(analyzeCandidate(CITY_COMPANY, provinceName, cityName, districtName,
                companies, users, excludedUserId).node());
        }
        DistUserRoleType currentRole = roleForCompanyLevel(targetLevel);
        DistUser currentUser = users.stream()
            .filter(user -> user.getRoleType() == currentRole)
            .filter(user -> Objects.equals(user.getCompanyId(), currentCompany.getId()))
            .filter(user -> excludedUserId == null || Objects.equals(user.getId(), excludedUserId))
            .findFirst().orElse(null);
        String currentState = currentUser == null ? ACCOUNT_MISSING
            : (isActiveUser(currentUser) ? RESOLVED : PENDING_ACTIVATION);
        chain.add(new ParentNode(targetLevel, currentRole.getCode(), provinceName, cityName, districtName,
            currentCompany, currentUser, currentState));
        return chain;
    }

    private DistUserRoleType roleForCompanyLevel(String level) {
        return switch (level) {
            case GROUP_COMPANY -> DistUserRoleType.ADMIN;
            case PROVINCE_COMPANY -> DistUserRoleType.PROVINCE_AGENT;
            case CITY_COMPANY -> DistUserRoleType.CITY_AGENT;
            default -> DistUserRoleType.DISTRICT_AGENT;
        };
    }

    private boolean matchesLevelRegion(String level, String provinceName, String cityName,
                                       String districtName, DistCompany company) {
        if (GROUP_COMPANY.equals(level)) return isGroupRoot(company);
        if (!same(provinceName, company.getProvinceName())) return false;
        if (PROVINCE_COMPANY.equals(level)) return true;
        if (!same(cityName, company.getCityName())) return false;
        return !DISTRICT_COMPANY.equals(level) || same(districtName, company.getDistrictName());
    }

    private record Candidate(DistCompany company, DistUser user, ParentNode node, String state) {
    }

    private DistUser findGroupAdmin(List<DistCompany> companies, List<DistUser> users, Long excludedUserId) {
        List<Long> groupIds = companies.stream().filter(this::isGroupRoot).map(DistCompany::getId).toList();
        return users.stream()
            .filter(user -> !Objects.equals(user.getId(), excludedUserId))
            .filter(this::isActiveUser)
            .filter(user -> user.getRoleType() == DistUserRoleType.ADMIN)
            .filter(user -> groupIds.contains(user.getCompanyId()))
            .min(Comparator.comparing(DistUser::getId, Comparator.nullsLast(Long::compareTo)))
            .orElse(null);
    }

    private DistCompany findParentCompany(DistCompany company, List<DistCompany> companies) {
        if (PROVINCE_COMPANY.equals(company.getCompanyType())) {
            return uniqueCompany(companies.stream().filter(this::isGroupRoot).toList(), "集团根主体");
        }
        if (CITY_COMPANY.equals(company.getCompanyType())) {
            List<DistCompany> provinces = companies.stream().filter(item -> isActiveCompany(item) && PROVINCE_COMPANY.equals(item.getCompanyType()))
                .filter(item -> same(item.getProvinceName(), company.getProvinceName()))
                .toList();
            return provinces.isEmpty() ? findGroupRoot(companies) : uniqueCompany(provinces, "同省省级主体");
        }
        List<DistCompany> cities = companies.stream().filter(item -> isActiveCompany(item) && CITY_COMPANY.equals(item.getCompanyType()))
            .filter(item -> same(item.getProvinceName(), company.getProvinceName())
                && same(item.getCityName(), company.getCityName()))
            .toList();
        if (!cities.isEmpty()) return uniqueCompany(cities, "同省市市级主体");
        List<DistCompany> provinces = companies.stream().filter(item -> isActiveCompany(item) && PROVINCE_COMPANY.equals(item.getCompanyType()))
            .filter(item -> same(item.getProvinceName(), company.getProvinceName())).toList();
        return provinces.isEmpty() ? findGroupRoot(companies) : uniqueCompany(provinces, "同省省级主体");
    }

    private DistCompany findGroupRoot(List<DistCompany> companies) {
        return uniqueCompany(companies.stream().filter(this::isGroupRoot).toList(), "集团根主体");
    }

    private DistCompany uniqueCompany(List<DistCompany> matches, String label) {
        if (matches.size() > 1) {
            throw new ServiceException("存在多个" + label + "，请先完成主体核对");
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    private boolean hasActiveCompany(DistUser user, List<DistCompany> companies, DistUserRoleType role) {
        String type = switch (role) {
            case PROVINCE_AGENT -> PROVINCE_COMPANY;
            case CITY_AGENT -> CITY_COMPANY;
            case DISTRICT_AGENT -> DISTRICT_COMPANY;
            default -> null;
        };
        return companies.stream().anyMatch(item -> Objects.equals(item.getId(), user.getCompanyId())
            && isActiveCompany(item) && Objects.equals(type, item.getCompanyType()));
    }

    private boolean sameRegion(String province, String city, DistCompany company, DistUserRoleType role) {
        if (!same(province, company.getProvinceName())) return false;
        return role == DistUserRoleType.PROVINCE_AGENT || same(city, company.getCityName());
    }

    private boolean isRegionalCompany(DistCompany company) {
        return isActiveCompany(company) && (PROVINCE_COMPANY.equals(company.getCompanyType())
            || CITY_COMPANY.equals(company.getCompanyType()) || DISTRICT_COMPANY.equals(company.getCompanyType()));
    }

    private boolean isGroupRoot(DistCompany company) {
        return isActiveCompany(company) && GROUP_COMPANY.equals(company.getCompanyType()) && company.getParentId() == null;
    }

    private boolean isActiveCompany(DistCompany company) {
        return company != null && "0".equals(company.getStatus());
    }

    private boolean isRegionalAgent(DistUser user) {
        return isActiveUser(user) && (user.getRoleType() == DistUserRoleType.PROVINCE_AGENT
            || user.getRoleType() == DistUserRoleType.CITY_AGENT || user.getRoleType() == DistUserRoleType.DISTRICT_AGENT);
    }

    private boolean isActiveUser(DistUser user) {
        return user != null && !Boolean.TRUE.equals(user.getStatus()) && "active".equalsIgnoreCase(user.getJobStatus());
    }

    private String roleLevel(DistUserRoleType role) {
        if (role == DistUserRoleType.PROVINCE_AGENT) return "province";
        if (role == DistUserRoleType.CITY_AGENT) return "city";
        return "district";
    }

    private boolean same(String left, String right) {
        return Objects.equals(normalize(left), normalize(right));
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String displayName(DistUser user) {
        return user == null ? "集团主公司" : (user.getRealName() == null || user.getRealName().isBlank()
            ? user.getUsername() : user.getRealName());
    }

    private DistUser copy(DistUser source) {
        DistUser target = new DistUser();
        target.setId(source.getId());
        target.setUsername(source.getUsername());
        target.setRealName(source.getRealName());
        target.setPhone(source.getPhone());
        target.setRoleType(source.getRoleType());
        target.setLevel(source.getLevel());
        target.setParentId(source.getParentId());
        target.setCompanyId(source.getCompanyId());
        target.setStatus(source.getStatus());
        target.setJobStatus(source.getJobStatus());
        target.setProvinceName(source.getProvinceName());
        target.setCityName(source.getCityName());
        target.setDistrictName(source.getDistrictName());
        return target;
    }
}
