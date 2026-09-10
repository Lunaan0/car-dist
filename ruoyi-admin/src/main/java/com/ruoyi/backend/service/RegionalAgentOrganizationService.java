package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserLevel;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistStoreMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.backend.service.impl.DistUserChangeLogService;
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

    /** 上级解析结果，供审核选项、建号返回值和最终校验共用。 */
    public static final class ParentResolution {
        private final DistUser parent;
        private final String source;
        private final boolean fallback;

        public ParentResolution(DistUser parent, String source, boolean fallback) {
            this.parent = parent;
            this.source = source;
            this.fallback = fallback;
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

    /**
     * 按申请区域解析代理账号上级。找不到真实区域代理时使用集团主公司账号。
     */
    public ParentResolution resolveParent(DistCompany company, String targetLevel,
                                           String provinceName, String cityName,
                                           String districtName, Long excludedUserId) {
        if (company == null) {
            throw new ServiceException("分公司主体不存在");
        }
        List<DistCompany> companies = companyMapper.selectList(null);
        List<DistUser> users = userMapper.selectList(null);
        DistUser regionalParent = findRegionalParent(targetLevel, provinceName, cityName,
            districtName, companies, users, excludedUserId);
        if (regionalParent != null) {
            boolean fallback = "district".equals(targetLevel)
                && regionalParent.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
            return new ParentResolution(regionalParent, REGIONAL_AGENT, fallback);
        }
        DistUser groupAdmin = findGroupAdmin(companies, users, excludedUserId);
        if (groupAdmin == null) {
            throw new ServiceException("请先配置集团主公司账号");
        }
        return new ParentResolution(groupAdmin, GROUP_COMPANY_SOURCE, true);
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
                    : (resolution.isFallback() ? "缺少同地区上级代理，暂挂集团主公司" : "同地区上级代理已就绪");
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
        DistUser regionalParent = findRegionalParent(roleLevel(agent.getRoleType()), company.getProvinceName(),
            company.getCityName(), company.getDistrictName(), companies, users, agent.getId());
        if (regionalParent != null) {
            boolean fallback = agent.getRoleType() == DistUserRoleType.DISTRICT_AGENT
                && regionalParent.getRoleType() == DistUserRoleType.PROVINCE_AGENT;
            return new ParentResolution(regionalParent, REGIONAL_AGENT, fallback);
        }
        DistUser groupAdmin = findGroupAdmin(companies, users, agent.getId());
        if (groupAdmin == null) {
            // 主体维护可以先保存，未配置集团账号时暂不强行改写现有 parent_id。
            return new ParentResolution(null, GROUP_COMPANY_SOURCE, true);
        }
        return new ParentResolution(groupAdmin, GROUP_COMPANY_SOURCE, true);
    }

    private DistUser findRegionalParent(String targetLevel, String provinceName, String cityName,
                                        String districtName, List<DistCompany> companies,
                                        List<DistUser> users, Long excludedUserId) {
        List<DistUserRoleType> roles = new ArrayList<>();
        if ("city".equals(targetLevel)) {
            roles.add(DistUserRoleType.PROVINCE_AGENT);
        } else if ("district".equals(targetLevel)) {
            roles.add(DistUserRoleType.CITY_AGENT);
            roles.add(DistUserRoleType.PROVINCE_AGENT);
        }
        for (DistUserRoleType role : roles) {
            List<DistUser> matches = users.stream()
                .filter(user -> !Objects.equals(user.getId(), excludedUserId))
                .filter(this::isActiveUser)
                .filter(user -> user.getRoleType() == role)
                .filter(user -> {
                    DistCompany parentCompany = companies.stream()
                        .filter(item -> Objects.equals(item.getId(), user.getCompanyId()))
                        .findFirst().orElse(null);
                    return parentCompany != null && sameRegion(provinceName, cityName, parentCompany, role);
                })
                .filter(user -> hasActiveCompany(user, companies, role))
                .toList();
            if (matches.size() > 1) {
                throw new ServiceException("同一行政区域存在多个有效上级代理，请先完成账号核对");
            }
            if (!matches.isEmpty()) {
                return matches.get(0);
            }
        }
        return null;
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
