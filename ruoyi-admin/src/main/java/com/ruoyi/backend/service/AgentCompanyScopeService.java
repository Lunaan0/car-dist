package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.backend.entity.domain.DistCompany;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.mapper.DistCompanyMapper;
import com.ruoyi.backend.mapper.DistUserMapper;
import com.ruoyi.common.exception.ServiceException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 以分公司树解析代理可见辖区；推广链和用户 parentId 均不能扩大该范围。 */
@Service
@RequiredArgsConstructor
public class AgentCompanyScopeService {
    private final AgentActivationService activationService;
    private final DistCompanyMapper companyMapper;
    private final DistUserMapper userMapper;

    public Scope resolve(Long userId, boolean requireEffective) {
        DistUser agent = activationService.requireAgent(userId);
        if (requireEffective) activationService.requireEffective(userId);
        if (agent.getCompanyId() == null) throw new ServiceException("代理账号未绑定分公司");
        List<DistCompany> companies = companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getStatus, "0"));
        Map<Long, DistCompany> index = new LinkedHashMap<>();
        Map<Long, List<DistCompany>> children = new LinkedHashMap<>();
        for (DistCompany item : companies) {
            index.put(item.getId(), item);
            children.computeIfAbsent(item.getParentId(), ignored -> new ArrayList<>()).add(item);
        }
        children.values().forEach(items -> items.sort(Comparator
            .comparing(DistCompany::getCompanyName, Comparator.nullsLast(String::compareTo))
            .thenComparing(DistCompany::getId, Comparator.nullsLast(Long::compareTo))));
        DistCompany current = index.get(agent.getCompanyId());
        if (current == null) throw new ServiceException("代理绑定的分公司不存在或已停用");
        Set<Long> companyIds = new LinkedHashSet<>();
        Set<Long> storeIds = new LinkedHashSet<>();
        ArrayDeque<DistCompany> queue = new ArrayDeque<>();
        queue.add(current);
        while (!queue.isEmpty()) {
            DistCompany item = queue.removeFirst();
            if (!companyIds.add(item.getId())) continue;
            if (item.getStoreId() != null) storeIds.add(item.getStoreId());
            queue.addAll(children.getOrDefault(item.getId(), List.of()));
        }
        List<DistCompany> scoped = companies.stream().filter(item -> companyIds.contains(item.getId())).toList();
        return new Scope(agent, current, children.getOrDefault(current.getId(), List.of()), companyIds, storeIds, scoped);
    }

    public DistUser requireDirectRepresentative(Long agentUserId, Long targetUserId) {
        Scope scope = resolve(agentUserId, true);
        DistUser target = userMapper.selectById(targetUserId);
        if (target == null || target.getCompanyId() == null) throw new ServiceException("直属下级不存在");
        boolean direct = scope.getDirectCompanies().stream().anyMatch(item -> Objects.equals(item.getId(), target.getCompanyId()));
        if (!direct) throw new ServiceException("只能查看或督办直属下级主体");
        return target;
    }

    public List<DistUser> listDirectRepresentatives(Scope scope) {
        Set<Long> ids = scope.getDirectCompanies().stream().map(DistCompany::getId)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) return List.of();
        return userMapper.selectList(new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getCompanyId, ids)
            .ne(DistUser::getRoleType, com.ruoyi.backend.enums.DistUserRoleType.OWNER)
            .orderByAsc(DistUser::getId));
    }

    /** 查询辖区内代理、门店负责人，过滤停用账号。 */
    public List<DistUser> listCompanyRepresentatives(Scope scope) {
        if (scope.getCompanyIds().isEmpty()) return List.of();
        return userMapper.selectList(new LambdaQueryWrapper<DistUser>()
            .in(DistUser::getCompanyId, scope.getCompanyIds())
            .in(DistUser::getRoleType, List.of(
                com.ruoyi.backend.enums.DistUserRoleType.PROVINCE_AGENT,
                com.ruoyi.backend.enums.DistUserRoleType.CITY_AGENT,
                com.ruoyi.backend.enums.DistUserRoleType.DISTRICT_AGENT,
                com.ruoyi.backend.enums.DistUserRoleType.STORE))
            .and(status -> status.isNull(DistUser::getStatus).or().eq(DistUser::getStatus, false))
            .orderByAsc(DistUser::getId));
    }

    /**
     * Returns stores in a company branch. Callers must first verify that the company is
     * within their authorized scope; this helper intentionally does not grant access.
     */
    public Set<Long> descendantStoreIds(Long companyId) {
        if (companyId == null) return Set.of();
        List<DistCompany> companies = companyMapper.selectList(new LambdaQueryWrapper<DistCompany>()
            .eq(DistCompany::getStatus, "0"));
        Map<Long, List<DistCompany>> children = new LinkedHashMap<>();
        Map<Long, DistCompany> index = new LinkedHashMap<>();
        for (DistCompany item : companies) {
            index.put(item.getId(), item);
            children.computeIfAbsent(item.getParentId(), ignored -> new ArrayList<>()).add(item);
        }
        DistCompany root = index.get(companyId);
        if (root == null) return Set.of();
        Set<Long> stores = new LinkedHashSet<>();
        ArrayDeque<DistCompany> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            DistCompany current = queue.removeFirst();
            if (current.getStoreId() != null) stores.add(current.getStoreId());
            queue.addAll(children.getOrDefault(current.getId(), List.of()));
        }
        return stores;
    }

    @Getter
    public static class Scope {
        private final DistUser agent;
        private final DistCompany company;
        private final List<DistCompany> directCompanies;
        private final Set<Long> companyIds;
        private final Set<Long> storeIds;
        private final List<DistCompany> companies;

        Scope(DistUser agent, DistCompany company, Collection<DistCompany> directCompanies,
              Set<Long> companyIds, Set<Long> storeIds, List<DistCompany> companies) {
            this.agent = agent;
            this.company = company;
            this.directCompanies = List.copyOf(directCompanies);
            this.companyIds = Set.copyOf(companyIds);
            this.storeIds = Set.copyOf(storeIds);
            this.companies = List.copyOf(companies);
        }

        Scope(DistUser agent, DistCompany company, Collection<DistCompany> directCompanies,
              Set<Long> companyIds, Set<Long> storeIds) {
            this(agent, company, directCompanies, companyIds, storeIds, List.of(company));
        }
    }
}
