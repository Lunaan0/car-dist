package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistEquityGrant;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppStoreEquityGrantVO;
import com.ruoyi.backend.entity.vo.AppStoreEquitySummaryVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 门店端股权服务。
 *
 * <p>面向店长提供门店股权期权的汇总查询和发放记录分页查询。
 * 所有查询均限定当前店长所属门店，避免跨门店数据泄露。请求参数不参与数据范围判定，
 * 防止店长通过拼接门店编号读取其他门店股权信息。</p>
 */
@Service
@RequiredArgsConstructor
public class AppStoreEquityService {

    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final IDistEquityGrantService distEquityGrantService;

    /**
     * 查询门店股权汇总数据。
     *
     * @param managerUserId 店长用户ID
     * @return 股权、期权、份额总额及发放记录统计
     */
    public AppStoreEquitySummaryVO getEquitySummary(Long managerUserId) {
        Long storeId = resolveStoreId(managerUserId);
        List<DistEquityGrant> grants = distEquityGrantService.list(
            new LambdaQueryWrapper<DistEquityGrant>()
                .eq(DistEquityGrant::getStoreId, storeId)
                .eq(DistEquityGrant::getTargetUserId, managerUserId)
        );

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
     * @param managerUserId 店长用户ID
     * @param pageNum       页码
     * @param pageSize      每页大小
     * @return 发放记录分页数据
     */
    public IPage<AppStoreEquityGrantVO> listGrants(Long managerUserId, Integer pageNum, Integer pageSize) {
        Long storeId = resolveStoreId(managerUserId);
        Page<DistEquityGrant> page = new Page<>(pageNum, pageSize);
        IPage<DistEquityGrant> grants = distEquityGrantService.page(page,
            new LambdaQueryWrapper<DistEquityGrant>()
                .eq(DistEquityGrant::getStoreId, storeId)
                .eq(DistEquityGrant::getTargetUserId, managerUserId)
                .orderByDesc(DistEquityGrant::getCreateTime)
        );
        Page<AppStoreEquityGrantVO> result = new Page<>(grants.getCurrent(), grants.getSize(), grants.getTotal());
        result.setRecords(grants.getRecords().stream().map(this::toAppGrantVo).toList());
        return result;
    }

    private AppStoreEquityGrantVO toAppGrantVo(DistEquityGrant grant) {
        return AppStoreEquityGrantVO.builder()
            .id(grant.getId())
            .grantNo(grant.getGrantNo())
            .batchNo(grant.getBatchNo())
            .targetLevel(grant.getTargetLevel())
            .targetRoleType(grant.getTargetRoleType())
            .targetName(grant.getTargetName())
            .provinceName(grant.getProvinceName())
            .cityName(grant.getCityName())
            .districtName(grant.getDistrictName())
            .storeName(grant.getStoreName())
            .equityAmount(grant.getEquityAmount())
            .optionAmount(grant.getOptionAmount())
            .shareQuantity(grant.getShareQuantity())
            .effectiveDate(grant.getEffectiveDate())
            .lockMonths(grant.getLockMonths())
            .unlockDate(grant.getUnlockDate())
            .payoutCondition(grant.getPayoutCondition())
            .officialNotice(grant.getOfficialNotice())
            .grantStatus(grant.getGrantStatus())
            .grantSubject(grant.getGrantSubject())
            .supplementaryRemark(grant.getSupplementaryRemark())
            .createTime(grant.getCreateTime())
            .build();
    }

    /**
     * 只从当前店长账号解析门店范围，确保查询不能越过登录人的数据边界。
     */
    private Long resolveStoreId(Long managerUserId) {
        DistUser manager = distUserService.getById(managerUserId);
        if (manager == null || manager.getRoleType() != DistUserRoleType.STORE || manager.getStoreId() == null) {
            throw new ServiceException("当前账号不是已绑定门店的店长");
        }
        DistStore store = distStoreService.getById(manager.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("所属门店不存在或已停用");
        }
        return store.getId();
    }
}
