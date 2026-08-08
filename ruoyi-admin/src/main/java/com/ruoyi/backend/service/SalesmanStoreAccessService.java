package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 业务员门店访问边界。
 *
 * <p>业务数据、订单和售后模块都必须采用完全一致的业务员有效性判断；集中在此处后，
 * 门店停用、账号停用或角色调整不会因某个入口遗漏校验而造成越权访问。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanStoreAccessService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    /**
     * 校验业务员账号及其归属门店均可用，并返回已校验的业务员实体供调用方读取基础信息。
     */
    public DistUser requireActiveSalesmanStore(Long salesmanId) {
        DistUser salesman = findActiveSalesmanStore(salesmanId);
        if (salesman == null) {
            throw new ServiceException("当前账号不是已绑定有效门店的业务员");
        }
        return salesman;
    }

    /** 查询有效业务员；允许无归属的业务返回 null。 */
    public DistUser findActiveSalesmanStore(Long salesmanId) {
        if (salesmanId == null) {
            return null;
        }
        DistUser salesman = distUserService.getById(salesmanId);
        if (salesman == null || salesman.getStoreId() == null
            || salesman.getRoleType() != DistUserRoleType.SALESMAN || Boolean.TRUE.equals(salesman.getStatus())
            || (StringUtils.isNotEmpty(salesman.getJobStatus()) && !"active".equals(salesman.getJobStatus()))) {
            return null;
        }
        DistStore store = distStoreService.getById(salesman.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            return null;
        }
        return salesman;
    }
}
