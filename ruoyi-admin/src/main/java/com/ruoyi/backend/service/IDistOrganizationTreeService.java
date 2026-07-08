package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.domain.DistOrganizationTree;

import java.util.Collection;
import java.util.Set;

/**
 * <p>
 * 分销组织架构关系表（闭包表） 服务类
 * </p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface IDistOrganizationTreeService extends IService<DistOrganizationTree> {

    void rebuildRelations(Collection<DistUser> users);

    Set<Long> listDescendantIds(Long ancestorId, Collection<DistUser> fallbackUsers);
}
