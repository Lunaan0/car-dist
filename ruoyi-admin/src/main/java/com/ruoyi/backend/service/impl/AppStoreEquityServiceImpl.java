package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppStoreEquitySummaryVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.service.AppStoreEquityService;
import com.ruoyi.backend.service.IDistEquityGrantService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 门店端股权服务实现。
 *
 * <p>先从当前店长账号解析 storeId，后续股权查询均使用该门店过滤。
 * 请求参数不参与数据范围判定，避免店长通过拼接门店编号读取其他门店股权信息。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreEquityServiceImpl implements AppStoreEquityService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistEquityGrantService distEquityGrantService;

    /**
     * 查询门店股权汇总数据。
     *
     * <p>聚合当前门店的股权总额、期权总额、总份额，以及发放记录总数和已生效记录数。
     * grantSubject 和 officialNotice 取第一条记录的快照值，用于前端展示。</p>
     */
    @Override
    public AppStoreEquitySummaryVO getEquitySummary(Long managerUserId) {
        StoreContext context = resolveStoreContext(managerUserId);

        // 查询当前门店的全部股权发放记录
        List<DistEquityGrant> grants = distEquityGrantService.list(
            new LambdaQueryWrapper<DistEquityGrant>()
                .eq(DistEquityGrant::getStoreId, context.storeId)
                .eq(DistEquityGrant::getTargetUserId, managerUserId)
        );

        // 聚合计算
        BigDecimal totalEquityAmount = grants.stream()
            .map(DistEquityGrant::getEquityAmount)
            .filter(amount -> amount != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalOptionAmount = grants.stream()
            .map(DistEquityGrant::getOptionAmount)
            .filter(amount -> amount != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalShareQuantity = grants.stream()
            .map(DistEquityGrant::getShareQuantity)
            .filter(amount -> amount != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        int grantCount = grants.size();
        int activeCount = (int) grants.stream()
            .filter(grant -> "active".equals(grant.getGrantStatus()))
            .count();

        // grantSubject 和 officialNotice 取第一条记录的快照值
        String grantSubject = grants.isEmpty() ? null : grants.get(0).getGrantSubject();
        String officialNotice = grants.isEmpty() ? null : grants.get(0).getOfficialNotice();

        return AppStoreEquitySummaryVO.builder()
            .totalEquityAmount(totalEquityAmount)
            .totalOptionAmount(totalOptionAmount)
            .totalShareQuantity(totalShareQuantity)
            .grantSubject(grantSubject)
            .officialNotice(officialNotice)
            .grantCount(grantCount)
            .activeCount(activeCount)
            .build();
    }

    /**
     * 分页查询门店股权发放记录。
     *
     * <p>按创建时间倒序返回当前门店的股权发放记录，直接返回实体原始字段。</p>
     */
    @Override
    public IPage<DistEquityGrant> listGrants(Long managerUserId, Integer pageNum, Integer pageSize) {
        StoreContext context = resolveStoreContext(managerUserId);

        Page<DistEquityGrant> page = new Page<>(pageNum, pageSize);
        return distEquityGrantService.page(page,
            new LambdaQueryWrapper<DistEquityGrant>()
                .eq(DistEquityGrant::getStoreId, context.storeId)
                .eq(DistEquityGrant::getTargetUserId, managerUserId)
                .orderByDesc(DistEquityGrant::getCreateTime)
        );
    }

    /**
     * 解析当前店长的门店上下文。
     *
     * <p>校验店长账号是否已绑定有效门店，返回门店ID和名称。
     * 与 AppStoreDashboardServiceImpl 的 resolveStoreContext 保持一致的校验逻辑。</p>
     */
    private StoreContext resolveStoreContext(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return new StoreContext(store.getId(), StringUtils.defaultIfBlank(store.getStoreName(), "未命名门店"));
    }

    private record StoreContext(Long storeId, String storeName) {
    }
}
