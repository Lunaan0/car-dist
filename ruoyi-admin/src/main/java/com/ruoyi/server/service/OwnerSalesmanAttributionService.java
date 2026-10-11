package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.OwnerSalesmanAttributionAdjustDTO;
import com.ruoyi.server.entity.dto.OwnerSalesmanAttributionQueryDTO;
import com.ruoyi.server.entity.vo.OwnerSalesmanAttributionVO;
import com.ruoyi.server.entity.vo.OwnerSalesmanOptionVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.server.mapper.DistOwnerSalesmanAttributionMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 统一解析配件、售后和充电业务使用的车主业务员归属。
 */
@Service
public class OwnerSalesmanAttributionService {

    /** App 端据此识别“需先购车”场景；使用稳定错误码，避免前端依赖中文异常文案。 */
    public static final int CAR_ORDER_REQUIRED_ERROR_CODE = 40901;

    static final String SOURCE_SALESMAN_REFERRAL = "salesman_referral";
    static final String SOURCE_INHERITED_REFERRAL = "inherited_referral";
    static final String SOURCE_LATEST_CAR_ORDER = "latest_car_order";
    static final String SOURCE_MANUAL_ASSIGNMENT = "manual_assignment";
    static final String SOURCE_STORE_MANAGER_REFERRAL = "store_manager_referral";
    static final String SOURCE_SELECTED_ORDER_STORE = "selected_order_store";
    static final String SOURCE_PURCHASE_STORE_FALLBACK = "purchase_store_fallback";

    private final DistOwnerSalesmanAttributionMapper attributionMapper;
    private final DistOrderMapper orderMapper;
    private final IDistUserService distUserService;
    private final SalesmanStoreAccessService salesmanStoreAccessService;
    private final IDistStoreService distStoreService;

    @Autowired
    public OwnerSalesmanAttributionService(DistOwnerSalesmanAttributionMapper attributionMapper,
                                           DistOrderMapper orderMapper,
                                           IDistUserService distUserService,
                                           SalesmanStoreAccessService salesmanStoreAccessService,
                                           IDistStoreService distStoreService) {
        this.attributionMapper = attributionMapper;
        this.orderMapper = orderMapper;
        this.distUserService = distUserService;
        this.salesmanStoreAccessService = salesmanStoreAccessService;
        this.distStoreService = distStoreService;
    }

    /** 兼容既有扩展模块的构造方式；生产 Bean 使用完整依赖构造器。 */
    public OwnerSalesmanAttributionService(DistOwnerSalesmanAttributionMapper attributionMapper,
                                           DistOrderMapper orderMapper,
                                           IDistUserService distUserService,
                                           SalesmanStoreAccessService salesmanStoreAccessService) {
        this(attributionMapper, orderMapper, distUserService, salesmanStoreAccessService, null);
    }

    /** 兼容旧测试/扩展模块构造方式；生产 Bean 始终使用带门店校验的构造器。 */
    public OwnerSalesmanAttributionService(DistOwnerSalesmanAttributionMapper attributionMapper,
                                           DistOrderMapper orderMapper,
                                           IDistUserService distUserService) {
        this(attributionMapper, orderMapper, distUserService, null, null);
    }

    /** 真实推广绑定成功后写入永久业务员归属；管理员后续修改推荐字段不会改写历史分佣事实。 */
    @Transactional(rollbackFor = Exception.class)
    public void bindPermanentReferral(Long ownerUserId, Long salesmanUserId) {
        if (ownerUserId == null || salesmanUserId == null) {
            return;
        }
        requireOwner(ownerUserId);
        DistUser salesman = requireSalesman(salesmanUserId);
        if (salesman == null) {
            DistUser candidate = distUserService.getById(salesmanUserId);
            if (candidate != null && DistUserRoleType.SALESMAN.equals(candidate.getRoleType())) {
                throw new ServiceException("推荐业务员账号或所属门店已停用，无法建立永久分佣归属");
            }
            return;
        }
        savePermanentAttribution(ownerUserId, salesman, SOURCE_SALESMAN_REFERRAL);
    }

    /**
     * 推广绑定完成后物化车主的业务员归属。直接推荐人及其上级推荐链中第一个有效业务员
     * 都可成为车主的永久归属；链路解析结果立即固化，避免后续售后下单依赖临时链路查询。
     */
    @Transactional(rollbackFor = Exception.class)
    public void bindFromPromoter(Long ownerUserId, Long promoterUserId) {
        if (ownerUserId == null || promoterUserId == null) {
            return;
        }
        requireOwner(ownerUserId);
        DistUser salesman = findReferralChainSalesman(promoterUserId);
        if (salesman == null) {
            return;
        }
        String sourceType = Objects.equals(salesman.getId(), promoterUserId)
            ? SOURCE_SALESMAN_REFERRAL : SOURCE_INHERITED_REFERRAL;
        savePermanentAttribution(ownerUserId, salesman, sourceType);
    }

    /** 分页展示全部车主，包含尚未形成业务员归属的车主。 */
    public IPage<OwnerSalesmanAttributionVO> listManagePage(OwnerSalesmanAttributionQueryDTO query) {
        OwnerSalesmanAttributionQueryDTO condition = query == null
            ? new OwnerSalesmanAttributionQueryDTO() : query;
        Page<OwnerSalesmanAttributionVO> page = new Page<>(
            PageUtils.normalizePageNum(condition.getPageNum()),
            PageUtils.normalizePageSize(condition.getPageSize(), 10, 100));
        return attributionMapper.selectManagePage(page,
            normalizeText(condition.getOwnerKeyword()),
            normalizeText(condition.getSalesmanKeyword()),
            condition.getStoreId(), normalizeText(condition.getSourceType()),
            condition.getPermanent(), condition.getAttributed());
    }

    /** 仅返回账号和门店均启用的业务员，后台不能把订单归属调整给不可分佣账号。 */
    public List<OwnerSalesmanOptionVO> listActiveSalesmanOptions(String keyword) {
        return attributionMapper.selectActiveSalesmanOptions(normalizeText(keyword));
    }

    /**
     * 人工修正只允许作用于普通购车归属。推荐业务员形成的永久事实不可由后台覆盖；
     * 人工分配在后台再次明确调整前持续有效，不能被后续订单中的直接推荐人静默改写。
     */
    @Transactional(rollbackFor = Exception.class)
    public void adjustByAdmin(OwnerSalesmanAttributionAdjustDTO dto) {
        adjustByAdmin(dto, SecurityUtils.getUsername());
    }

    /** 包可见重载便于在不构造安全上下文的单元测试中验证归属规则。 */
    void adjustByAdmin(OwnerSalesmanAttributionAdjustDTO dto, String operator) {
        DistUser owner = distUserService.getById(dto.getOwnerUserId());
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(owner)) {
            throw new ServiceException("车主用户不存在");
        }
        DistOwnerSalesmanAttribution existing = findByOwner(dto.getOwnerUserId());
        if (existing != null && Boolean.TRUE.equals(existing.getPermanent())) {
            throw new ServiceException("推荐业务员归属为永久事实，不允许人工调整");
        }
        DistUser salesman = requireSalesman(dto.getSalesmanUserId());
        if (salesman == null) {
            throw new ServiceException("所选业务员账号或所属门店不可用");
        }
        LocalDateTime now = LocalDateTime.now();
        CarOrder latestOrder = findLatestCarOrder(dto.getOwnerUserId());
        String reason = dto.getReason().trim();
        if (existing == null) {
            DistOwnerSalesmanAttribution entity = buildAttribution(
                dto.getOwnerUserId(), salesman, SOURCE_MANUAL_ASSIGNMENT, latestOrder, false, now);
            entity.setCreateBy(operator);
            entity.setUpdateBy(operator);
            entity.setUpdateTime(DateUtils.getNowDate());
            entity.setRemark(reason);
            try {
                attributionMapper.insert(entity);
                return;
            } catch (DuplicateKeyException ignored) {
                existing = findByOwner(dto.getOwnerUserId());
                if (existing != null && Boolean.TRUE.equals(existing.getPermanent())) {
                    throw new ServiceException("推荐业务员归属已并发写入，不允许人工调整");
                }
                if (existing == null) {
                    throw new ServiceException("归属并发写入失败，请刷新后重试");
                }
            }
        }
        int updated = attributionMapper.update(null, new LambdaUpdateWrapper<DistOwnerSalesmanAttribution>()
            .eq(DistOwnerSalesmanAttribution::getId, existing.getId())
            .eq(DistOwnerSalesmanAttribution::getPermanent, false)
            .set(DistOwnerSalesmanAttribution::getSalesmanUserId, salesman.getId())
            .set(DistOwnerSalesmanAttribution::getStoreId, salesman.getStoreId())
            .set(DistOwnerSalesmanAttribution::getSourceType, SOURCE_MANUAL_ASSIGNMENT)
            .set(DistOwnerSalesmanAttribution::getSourceOrderId, latestOrder == null ? null : latestOrder.getId())
            .set(DistOwnerSalesmanAttribution::getSourceOrderNo, latestOrder == null ? null : latestOrder.getOrderNo())
            .set(DistOwnerSalesmanAttribution::getSourceOrderTime,
                latestOrder == null ? null : DateUtils.toLocalDateTime(latestOrder.getCreateTime()))
            .set(DistOwnerSalesmanAttribution::getBoundTime, now)
            .set(DistOwnerSalesmanAttribution::getLastResolvedTime, now)
            .set(DistOwnerSalesmanAttribution::getUpdateBy, operator)
            .set(DistOwnerSalesmanAttribution::getUpdateTime, DateUtils.getNowDate())
            .set(DistOwnerSalesmanAttribution::getRemark, reason));
        if (updated == 0) {
            throw new ServiceException("归属已被其他操作更新，请刷新后重试");
        }
    }

    /**
     * 解析服务订单归属。购车资格仍是下单前置条件，但业务员归属缺失不再阻断订单。
     * 门店优先取本单选择的履约门店，其次取有效业务员或店长所属门店；没有推荐人员时，
     * 使用车主最近一笔已完成并交付的购车订单门店。
     */
    @Transactional(rollbackFor = Exception.class)
    public ResolvedAttribution resolveForBusinessOrder(Long ownerUserId, Long selectedStoreId) {
        if (ownerUserId == null) {
            throw new ServiceException("当前车主没有有效购车订单，请先选车购车",
                CAR_ORDER_REQUIRED_ERROR_CODE);
        }

        // 保留原有购车资格检查；仅当没有可用于业务员解析的新车订单时，才允许已完成交付的
        // 二手车订单作为车主购车事实，避免因没有业务员而误拦截真实车主。
        CarOrder attributionOrder = findLatestCarOrder(ownerUserId);
        CarOrder latestCompletedOrder = null;
        if (attributionOrder == null) {
            latestCompletedOrder = findLatestCompletedCarOrder(ownerUserId);
            attributionOrder = latestCompletedOrder;
        }
        if (attributionOrder == null) {
            throw new ServiceException("当前车主没有有效购车订单，请先选车购车",
                CAR_ORDER_REQUIRED_ERROR_CODE);
        }

        ResolvedAttribution salesmanAttribution = resolve(ownerUserId, true, attributionOrder);

        // 明确选择的履约门店代表本单服务归属，优先于车主原购车渠道。
        if (selectedStoreId != null) {
            return withStore(salesmanAttribution, ownerUserId,
                requireActiveStore(selectedStoreId), SOURCE_SELECTED_ORDER_STORE);
        }
        if (salesmanAttribution != null) {
            return withStore(salesmanAttribution, ownerUserId,
                requireActiveStore(salesmanAttribution.storeId()), salesmanAttribution.sourceType());
        }

        DistUser owner = distUserService.getById(ownerUserId);
        if (owner == null) {
            throw new ServiceException("当前车主不存在，无法解析订单归属");
        }
        Long managerStoreId = findReferralChainStoreManager(owner.getReferrerId());
        if (managerStoreId == null) {
            managerStoreId = findReferralChainStoreManager(attributionOrder.getReferrerUserId());
        }
        if (managerStoreId != null) {
            return new ResolvedAttribution(null, ownerUserId, null,
                requireActiveStore(managerStoreId), SOURCE_STORE_MANAGER_REFERRAL, false);
        }

        if (latestCompletedOrder == null) {
            latestCompletedOrder = findLatestCompletedCarOrder(ownerUserId);
        }
        Long fallbackStoreId = latestCompletedOrder == null ? null : latestCompletedOrder.getStoreId();
        return new ResolvedAttribution(null, ownerUserId, null,
            requireActiveStore(fallbackStoreId), SOURCE_PURCHASE_STORE_FALLBACK, false);
    }

    /**
     * 仅校验车主是否存在可用购车订单。
     *
     * <p>配件商城的准入规则只要求车主已购车；业务员归属仅用于补充订单负责人和收益快照，
     * 不能因为历史订单未填写业务员而阻止车主购买配件。</p>
     */
    public void requireCarOrder(Long ownerUserId) {
        if (ownerUserId == null || findLatestCarOrder(ownerUserId) == null) {
            throw new ServiceException("当前车主没有有效购车订单，请先选车购车",
                CAR_ORDER_REQUIRED_ERROR_CODE);
        }
    }

    /** 解析可选的业务员归属；调用方需自行执行其业务需要的购车资格校验。 */
    @Transactional(rollbackFor = Exception.class)
    public ResolvedAttribution resolveOptional(Long ownerUserId) {
        return resolve(ownerUserId, false, null);
    }

    private ResolvedAttribution resolve(Long ownerUserId, boolean requireCarOrder, CarOrder latestOrder) {
        if (ownerUserId == null) {
            return null;
        }
        DistUser owner = distUserService.getById(ownerUserId);
        if (owner == null) {
            throw new ServiceException("当前车主不存在，无法解析业务员归属");
        }

        DistOwnerSalesmanAttribution existing = findByOwner(ownerUserId);
        if (requireCarOrder && latestOrder == null) {
            return null;
        }
        if (existing != null && Boolean.TRUE.equals(existing.getPermanent())) {
            return refreshAndResolve(existing);
        }

        if (existing != null && SOURCE_MANUAL_ASSIGNMENT.equals(existing.getSourceType())) {
            return refreshAndResolve(existing);
        }

        if (latestOrder == null) latestOrder = findLatestCarOrder(ownerUserId);
        if (requireCarOrder && latestOrder == null) return null;

        // 链路中的有效业务员优先于订单推荐人。中间车主尚未生成归属快照时继续向上查找，
        // 找到后立即为当前车主固化永久归属，避免维保、救援等后续订单再次被链路缺口拦截。
        DistUser referralSalesman = findReferralChainSalesman(owner.getReferrerId());
        if (referralSalesman != null) {
            DistOwnerSalesmanAttribution inherited = savePermanentAttribution(
                ownerUserId, referralSalesman, SOURCE_INHERITED_REFERRAL);
            return refreshAndResolve(inherited);
        }
        if (latestOrder == null) return null;
        DistUser orderSalesman = requireSalesman(latestOrder.getReferrerUserId());
        if (orderSalesman == null) {
            return inheritPromoterSalesmanAttribution(ownerUserId, latestOrder.getReferrerUserId());
        }
        DistOwnerSalesmanAttribution current = saveLatestOrderAttribution(
            ownerUserId, latestOrder, orderSalesman, existing);
        return refreshAndResolve(current);
    }

    /**
     * 为已存在购车订单补偿推荐业务员归属。
     *
     * <p>该方法仅由 {@link #resolve(Long, boolean, CarOrder)} 在当前车主没有永久归属、人工归属
     * 和直接业务员推荐归属时调用。复用绑定推广关系时的规则，确保 App 下单、历史订单补偿和
     * 新用户扫码绑定使用完全一致的“车主推荐人 -> 推荐人业务员”口径。</p>
     */
    private ResolvedAttribution inheritPromoterSalesmanAttribution(Long ownerUserId, Long promoterUserId) {
        if (promoterUserId == null) {
            return null;
        }
        bindFromPromoter(ownerUserId, promoterUserId);
        DistOwnerSalesmanAttribution inherited = findByOwner(ownerUserId);
        return inherited == null ? null : refreshAndResolve(inherited);
    }

    /**
     * 从直接推荐人开始向上寻找第一个可用业务员。先复用链路节点已固化的归属，避免重复
     * 推导；没有归属时继续读取该节点的推荐人。循环链或异常数据最多遍历 100 层后终止。
     */
    private DistUser findReferralChainSalesman(Long promoterUserId) {
        Long currentUserId = promoterUserId;
        Set<Long> visited = new HashSet<>();
        while (currentUserId != null && visited.add(currentUserId) && visited.size() <= 100) {
            DistUser current = distUserService.getById(currentUserId);
            if (current == null) return null;

            DistUser directSalesman = requireSalesman(currentUserId);
            if (directSalesman != null) return directSalesman;

            DistOwnerSalesmanAttribution attribution = findByOwner(currentUserId);
            if (attribution != null) {
                DistUser attributedSalesman = requireSalesman(attribution.getSalesmanUserId());
                if (attributedSalesman != null) return attributedSalesman;
            }
            currentUserId = current.getReferrerId();
        }
        return null;
    }

    private DistOwnerSalesmanAttribution findByOwner(Long ownerUserId) {
        return attributionMapper.selectOne(new LambdaQueryWrapper<DistOwnerSalesmanAttribution>()
            .eq(DistOwnerSalesmanAttribution::getOwnerUserId, ownerUserId)
            .last("LIMIT 1"), false);
    }

    private CarOrder findLatestCarOrder(Long ownerUserId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .eq(CarOrder::getOrderType, "new_car")
            .and(wrapper -> wrapper.ne(CarOrder::getOrderStatus, CarOrderStatus.CANCELED)
                .or().isNull(CarOrder::getOrderStatus))
            .and(wrapper -> wrapper.eq(CarOrder::getCustomerUserId, ownerUserId)
                .or(nested -> nested.isNull(CarOrder::getCustomerUserId)
                    .eq(CarOrder::getUserId, ownerUserId)))
            .orderByDesc(CarOrder::getCreateTime)
            .orderByDesc(CarOrder::getId)
            .last("LIMIT 1"), false);
    }

    private CarOrder findLatestCompletedCarOrder(Long ownerUserId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<CarOrder>()
            .in(CarOrder::getOrderType, List.of("new_car", "used_car"))
            .eq(CarOrder::getOrderStatus, CarOrderStatus.COMPLETED)
            .isNotNull(CarOrder::getDeliveredTime)
            .isNull(CarOrder::getCancelledTime)
            .and(wrapper -> wrapper.eq(CarOrder::getCustomerUserId, ownerUserId)
                .or(nested -> nested.isNull(CarOrder::getCustomerUserId)
                    .eq(CarOrder::getUserId, ownerUserId)))
            .orderByDesc(CarOrder::getCreateTime)
            .orderByDesc(CarOrder::getId)
            .last("LIMIT 1"), false);
    }

    private Long findReferralChainStoreManager(Long promoterUserId) {
        Long currentUserId = promoterUserId;
        Set<Long> visited = new HashSet<>();
        while (currentUserId != null && visited.add(currentUserId) && visited.size() <= 100) {
            DistUser current = distUserService.getById(currentUserId);
            if (current == null) {
                return null;
            }
            if (DistUserRoleType.STORE.equals(current.getRoleType())
                && !Boolean.TRUE.equals(current.getStatus()) && current.getStoreId() != null
                && isActiveStore(current.getStoreId())) {
                return current.getStoreId();
            }
            currentUserId = current.getReferrerId();
        }
        return null;
    }

    private boolean isActiveStore(Long storeId) {
        if (storeId == null || distStoreService == null) {
            return false;
        }
        DistStore store = distStoreService.getById(storeId);
        return store != null && "0".equals(store.getStatus());
    }

    private Long requireActiveStore(Long storeId) {
        if (storeId == null || (distStoreService != null && !isActiveStore(storeId))) {
            throw new ServiceException("无法确定有效的订单履约门店，请联系门店处理");
        }
        return storeId;
    }

    private ResolvedAttribution withStore(ResolvedAttribution attribution, Long ownerUserId,
                                          Long storeId, String sourceType) {
        if (attribution == null) {
            return new ResolvedAttribution(null, ownerUserId, null, storeId, sourceType, false);
        }
        return new ResolvedAttribution(attribution.attributionId(), ownerUserId,
            attribution.salesmanUserId(), storeId, sourceType, attribution.permanent());
    }

    private DistUser requireSalesman(Long userId) {
        if (userId == null) {
            return null;
        }
        if (salesmanStoreAccessService != null) {
            return salesmanStoreAccessService.findActiveSalesmanStore(userId);
        }
        DistUser user = distUserService.getById(userId);
        return user != null && DistUserRoleType.SALESMAN.equals(user.getRoleType()) ? user : null;
    }

    private DistUser requireOwner(Long ownerUserId) {
        DistUser owner = distUserService.getById(ownerUserId);
        if (!com.ruoyi.server.utils.DistUserIdentitySupport.hasOwnerIdentity(owner)) {
            throw new ServiceException("车主用户不存在");
        }
        return owner;
    }

    private DistOwnerSalesmanAttribution savePermanentAttribution(Long ownerUserId,
                                                                   DistUser salesman,
                                                                   String sourceType) {
        DistOwnerSalesmanAttribution existing = findByOwner(ownerUserId);
        if (existing != null && Boolean.TRUE.equals(existing.getPermanent())) {
            if (!Objects.equals(existing.getSalesmanUserId(), salesman.getId())) {
                throw new ServiceException("车主已存在其他永久推荐业务员归属");
            }
            return existing;
        }
        if (existing != null) {
            DistOwnerSalesmanAttribution saved =
                saveReferralAttribution(ownerUserId, salesman, sourceType, existing);
            assertSamePermanentSalesman(saved, salesman.getId());
            return saved;
        }
        DistOwnerSalesmanAttribution saved = insertAttribution(
            ownerUserId, salesman, sourceType, null, true, LocalDateTime.now());
        assertSamePermanentSalesman(saved, salesman.getId());
        return saved;
    }

    private void assertSamePermanentSalesman(DistOwnerSalesmanAttribution saved, Long salesmanUserId) {
        if (saved == null || !Boolean.TRUE.equals(saved.getPermanent())
            || !Objects.equals(saved.getSalesmanUserId(), salesmanUserId)) {
            throw new ServiceException("车主已存在其他永久推荐业务员归属");
        }
    }

    private DistOwnerSalesmanAttribution saveReferralAttribution(Long ownerUserId,
                                                                  DistUser salesman,
                                                                  String sourceType,
                                                                  DistOwnerSalesmanAttribution existing) {
        LocalDateTime now = LocalDateTime.now();
        if (existing != null) {
            attributionMapper.update(null, new LambdaUpdateWrapper<DistOwnerSalesmanAttribution>()
                .eq(DistOwnerSalesmanAttribution::getId, existing.getId())
                .eq(DistOwnerSalesmanAttribution::getPermanent, false)
                .set(DistOwnerSalesmanAttribution::getSalesmanUserId, salesman.getId())
                .set(DistOwnerSalesmanAttribution::getStoreId, salesman.getStoreId())
                .set(DistOwnerSalesmanAttribution::getSourceType, sourceType)
                .set(DistOwnerSalesmanAttribution::getSourceOrderId, null)
                .set(DistOwnerSalesmanAttribution::getSourceOrderNo, null)
                .set(DistOwnerSalesmanAttribution::getSourceOrderTime, null)
                .set(DistOwnerSalesmanAttribution::getPermanent, true)
                .set(DistOwnerSalesmanAttribution::getBoundTime, now)
                .set(DistOwnerSalesmanAttribution::getLastResolvedTime, now));
            return findByOwner(ownerUserId);
        }
        return insertAttribution(ownerUserId, salesman, sourceType, null, true, now);
    }

    private DistOwnerSalesmanAttribution saveLatestOrderAttribution(Long ownerUserId,
                                                                     CarOrder order,
                                                                     DistUser salesman,
                                                                     DistOwnerSalesmanAttribution existing) {
        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            return insertAttribution(ownerUserId, salesman, SOURCE_LATEST_CAR_ORDER, order, false, now);
        }
        LocalDateTime orderTime = DateUtils.toLocalDateTime(order.getCreateTime());
        if (isOlderThanExisting(existing, orderTime, order.getId())) {
            attributionMapper.update(null, new LambdaUpdateWrapper<DistOwnerSalesmanAttribution>()
                .eq(DistOwnerSalesmanAttribution::getId, existing.getId())
                .set(DistOwnerSalesmanAttribution::getLastResolvedTime, now));
            return existing;
        }
        if (!Objects.equals(existing.getSourceOrderId(), order.getId())
            || !Objects.equals(existing.getSalesmanUserId(), salesman.getId())
            || !Objects.equals(existing.getStoreId(), salesman.getStoreId())) {
            LambdaUpdateWrapper<DistOwnerSalesmanAttribution> update =
                new LambdaUpdateWrapper<DistOwnerSalesmanAttribution>()
                .eq(DistOwnerSalesmanAttribution::getId, existing.getId())
                .eq(DistOwnerSalesmanAttribution::getPermanent, false)
                .set(DistOwnerSalesmanAttribution::getSalesmanUserId, salesman.getId())
                .set(DistOwnerSalesmanAttribution::getStoreId, salesman.getStoreId())
                .set(DistOwnerSalesmanAttribution::getSourceType, SOURCE_LATEST_CAR_ORDER)
                .set(DistOwnerSalesmanAttribution::getSourceOrderId, order.getId())
                .set(DistOwnerSalesmanAttribution::getSourceOrderNo, order.getOrderNo())
                .set(DistOwnerSalesmanAttribution::getSourceOrderTime, orderTime)
                .set(DistOwnerSalesmanAttribution::getBoundTime, now)
                .set(DistOwnerSalesmanAttribution::getLastResolvedTime, now);
            if (orderTime != null) {
                update.and(wrapper -> wrapper.isNull(DistOwnerSalesmanAttribution::getSourceOrderTime)
                    .or().lt(DistOwnerSalesmanAttribution::getSourceOrderTime, orderTime)
                    .or(nested -> nested.eq(DistOwnerSalesmanAttribution::getSourceOrderTime, orderTime)
                        .lt(DistOwnerSalesmanAttribution::getSourceOrderId, order.getId())));
            }
            attributionMapper.update(null, update);
        } else {
            attributionMapper.update(null, new LambdaUpdateWrapper<DistOwnerSalesmanAttribution>()
                .eq(DistOwnerSalesmanAttribution::getId, existing.getId())
                .set(DistOwnerSalesmanAttribution::getLastResolvedTime, now));
        }
        return findByOwner(ownerUserId);
    }

    private DistOwnerSalesmanAttribution insertAttribution(Long ownerUserId,
                                                            DistUser salesman,
                                                            String sourceType,
                                                            CarOrder order,
                                                            boolean permanent,
                                                            LocalDateTime now) {
        DistOwnerSalesmanAttribution entity = buildAttribution(
            ownerUserId, salesman, sourceType, order, permanent, now);
        entity.setCreateBy("owner-attribution");
        try {
            attributionMapper.insert(entity);
            return entity;
        } catch (DuplicateKeyException duplicate) {
            DistOwnerSalesmanAttribution concurrent = findByOwner(ownerUserId);
            if (concurrent != null) {
                return Boolean.TRUE.equals(concurrent.getPermanent())
                    ? concurrent : resolveConcurrentNonPermanent(ownerUserId, salesman, sourceType, order, concurrent);
            }
            throw duplicate;
        }
    }

    private DistOwnerSalesmanAttribution buildAttribution(Long ownerUserId,
                                                           DistUser salesman,
                                                           String sourceType,
                                                           CarOrder order,
                                                           boolean permanent,
                                                           LocalDateTime now) {
        DistOwnerSalesmanAttribution entity = new DistOwnerSalesmanAttribution();
        entity.setOwnerUserId(ownerUserId);
        entity.setSalesmanUserId(salesman.getId());
        entity.setStoreId(salesman.getStoreId());
        entity.setSourceType(sourceType);
        entity.setSourceOrderId(order == null ? null : order.getId());
        entity.setSourceOrderNo(order == null ? null : order.getOrderNo());
        entity.setSourceOrderTime(order == null ? null : DateUtils.toLocalDateTime(order.getCreateTime()));
        entity.setPermanent(permanent);
        entity.setBoundTime(now);
        entity.setLastResolvedTime(now);
        return entity;
    }

    private DistOwnerSalesmanAttribution resolveConcurrentNonPermanent(Long ownerUserId,
                                                                        DistUser salesman,
                                                                        String sourceType,
                                                                        CarOrder order,
                                                                        DistOwnerSalesmanAttribution concurrent) {
        if (SOURCE_SALESMAN_REFERRAL.equals(sourceType) || SOURCE_INHERITED_REFERRAL.equals(sourceType)) {
            if (Boolean.TRUE.equals(concurrent.getPermanent())) {
                return concurrent;
            }
            return saveReferralAttribution(ownerUserId, salesman, sourceType, concurrent);
        }
        return saveLatestOrderAttribution(ownerUserId, order, salesman, concurrent);
    }

    private ResolvedAttribution refreshAndResolve(DistOwnerSalesmanAttribution existing) {
        DistUser salesman = requireSalesman(existing.getSalesmanUserId());
        if (salesman == null) {
            return null;
        }
        if (!Objects.equals(existing.getStoreId(), salesman.getStoreId())) {
            // 归属表保存的是订单创建时快照，业务员转店不应改写历史订单的分佣门店。
            return toResolved(existing, salesman);
        }
        return toResolved(existing, salesman);
    }

    private boolean isOlderThanExisting(DistOwnerSalesmanAttribution existing,
                                        LocalDateTime candidateTime, Long candidateId) {
        LocalDateTime currentTime = existing.getSourceOrderTime();
        if (currentTime == null || candidateTime == null) {
            return false;
        }
        return candidateTime.isBefore(currentTime)
            || (candidateTime.equals(currentTime) && candidateId != null
                && existing.getSourceOrderId() != null && candidateId < existing.getSourceOrderId());
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private ResolvedAttribution toResolved(DistOwnerSalesmanAttribution entity, DistUser salesman) {
        if (entity == null || salesman == null) {
            return null;
        }
        return new ResolvedAttribution(entity.getId(), entity.getOwnerUserId(), salesman.getId(),
            salesman.getStoreId(), entity.getSourceType(), Boolean.TRUE.equals(entity.getPermanent()));
    }

    public record ResolvedAttribution(Long attributionId,
                                      Long ownerUserId,
                                      Long salesmanUserId,
                                      Long storeId,
                                      String sourceType,
                                      boolean permanent) {
    }
}
