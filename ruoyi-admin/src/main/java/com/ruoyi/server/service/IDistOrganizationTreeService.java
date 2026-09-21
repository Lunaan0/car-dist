package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.ruoyi.server.entity.domain.DistOrganizationTree;

import com.ruoyi.server.entity.domain.DistStore;

import com.ruoyi.server.entity.domain.DistUser;

import com.ruoyi.server.entity.vo.DistUserTreeNodeVO;

import com.ruoyi.server.enums.DistUserLevel;

import com.ruoyi.server.enums.DistUserRoleType;

import com.ruoyi.server.mapper.DistOrganizationTreeMapper;

import com.ruoyi.server.utils.DistUserDisplayUtils;

import com.ruoyi.common.exception.ServiceException;

import org.springframework.stereotype.Service;

import java.util.ArrayDeque;

import java.util.ArrayList;

import java.util.Collection;

import java.util.Collections;

import java.util.Comparator;

import java.util.Deque;

import java.util.HashMap;

import java.util.HashSet;

import java.util.LinkedHashSet;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.Set;

import java.util.stream.Collectors;

import com.baomidou.mybatisplus.extension.service.IService;

/** DistOrganizationTree 表的 MyBatis-Plus 服务契约。 */
public interface IDistOrganizationTreeService extends IService<DistOrganizationTree> {
    void rebuildRelations(Collection<DistUser> users);
    Set<Long> listDescendantIds(Long ancestorId, Collection<DistUser> fallbackUsers);
    List<Long> listSubtreeIds(Long ancestorId, boolean ancestorExists);
    List<DistUserTreeNodeVO> buildTree(Collection<DistUser> users);
    List<DistUserTreeNodeVO> buildTree(Collection<DistUser> users, Collection<DistStore> stores);
    void applyLazyMetadata(Collection<DistUserTreeNodeVO> nodes, Map<Long, Integer> childCounts);
}
