package com.ruoyi.server.service;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarGift;
import com.ruoyi.server.entity.domain.CarOrder;
import com.ruoyi.server.entity.domain.CarOrderGift;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.dto.CarOrderGiftBatchIssueDTO;
import com.ruoyi.server.entity.dto.StoreCarOrderGiftBatchSaveDTO;
import com.ruoyi.server.entity.dto.StoreCarGiftOptionQueryDTO;
import com.ruoyi.server.entity.dto.CarOrderGiftOrderOptionQueryDTO;
import com.ruoyi.server.entity.dto.CarOrderGiftQueryDTO;
import com.ruoyi.server.entity.dto.CarOrderGiftSaveDTO;
import com.ruoyi.server.entity.vo.CarGiftOptionVO;
import com.ruoyi.server.entity.vo.CarOrderGiftManageVO;
import com.ruoyi.server.entity.vo.CarOrderGiftOrderOptionVO;
import com.ruoyi.server.entity.vo.CarOrderGiftPublicVO;
import com.ruoyi.server.enums.CarOrderStatus;
import com.ruoyi.server.enums.DistUserRoleType;
import com.ruoyi.server.mapper.CarGiftMapper;
import com.ruoyi.server.mapper.CarOrderGiftMapper;
import com.ruoyi.server.mapper.DistOrderMapper;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/** 购车订单礼品登记与发放服务。 */
@Service
public class CarOrderGiftService {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_ISSUED = "issued";
    static final int MAX_QUANTITY = 9999;
    static final int MAX_REMARK_LENGTH = 500;
    private static final String PERM_ADD = "dist:car-gift:add";
    private static final String PERM_EDIT = "dist:car-gift:edit";
    private static final String PERM_REMOVE = "dist:car-gift:remove";
    private static final String PERM_ISSUE = "dist:car-gift:issue";

    private final CarOrderGiftMapper carOrderGiftMapper;
    private final CarGiftMapper carGiftMapper;
    private final DistOrderMapper distOrderMapper;
    private final IOrderService orderService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;
    private final ObjectStorageService objectStorageService;

    @Autowired
    public CarOrderGiftService(CarOrderGiftMapper carOrderGiftMapper, CarGiftMapper carGiftMapper,
                               DistOrderMapper distOrderMapper, IOrderService orderService,
                               IDistUserService distUserService, IDistStoreService distStoreService,
                               ObjectStorageService objectStorageService) {
        this.carOrderGiftMapper = carOrderGiftMapper;
        this.carGiftMapper = carGiftMapper;
        this.distOrderMapper = distOrderMapper;
        this.orderService = orderService;
        this.distUserService = distUserService;
        this.distStoreService = distStoreService;
        this.objectStorageService = objectStorageService;
    }

    /** 兼容仅覆盖后台订单礼品规则的旧单元测试构造方式。 */
    public CarOrderGiftService(CarOrderGiftMapper carOrderGiftMapper, CarGiftMapper carGiftMapper,
                               DistOrderMapper distOrderMapper, IOrderService orderService) {
        this(carOrderGiftMapper, carGiftMapper, distOrderMapper, orderService, null, null, null);
    }

    public IPage<CarOrderGiftManageVO> listPage(CarOrderGiftQueryDTO queryDTO) {
        CarOrderGiftQueryDTO query = queryDTO == null ? new CarOrderGiftQueryDTO() : queryDTO;
        query.setOrderNo(trimToNull(query.getOrderNo()));
        query.setCustomerKeyword(trimToNull(query.getCustomerKeyword()));
        query.setGiftName(trimToNull(query.getGiftName()));
        Page<CarOrderGiftManageVO> page = new Page<>(PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 10, 100));
        IPage<CarOrderGiftManageVO> result = carOrderGiftMapper.selectManagePage(page, query, null);
        result.getRecords().forEach(this::attachImageUrl);
        return result;
    }

    public List<CarOrderGiftOrderOptionVO> listOrderOptions(CarOrderGiftOrderOptionQueryDTO queryDTO) {
        CarOrderGiftOrderOptionQueryDTO query = queryDTO == null
            ? new CarOrderGiftOrderOptionQueryDTO() : queryDTO;
        int limit = query.getLimit() == null ? 30 : Math.max(1, Math.min(query.getLimit(), 100));
        return carOrderGiftMapper.selectOrderOptions(trimToNull(query.getKeyword()), limit, null);
    }

    public List<CarGiftOptionVO> listStoreGiftOptions(Long storeUserId, Long orderId,
                                                        StoreCarGiftOptionQueryDTO queryDTO) {
        requireStoreOrder(storeUserId, orderId, false);
        StoreCarGiftOptionQueryDTO query = queryDTO == null ? new StoreCarGiftOptionQueryDTO() : queryDTO;
        String keyword = trimToNull(query.getKeyword());
        if (keyword != null && keyword.length() > 100) throw new ServiceException("搜索关键词不能超过100个字符");
        int pageNum = query.getPageNum() == null ? 1 : Math.max(1, query.getPageNum());
        int pageSize = query.getPageSize() == null ? 20 : Math.min(50, Math.max(1, query.getPageSize()));
        List<CarGiftOptionVO> options = carGiftMapper.selectStoreOptions(
            keyword, (pageNum - 1) * pageSize, pageSize);
        options.forEach(option -> option.setImageUrl(buildPublicImageUrl(option.getImageObjectKey())));
        return options;
    }

    public List<CarOrderGiftPublicVO> listPublicByOrderId(Long orderId) {
        if (orderId == null) return List.of();
        List<CarOrderGiftPublicVO> gifts = carOrderGiftMapper.selectPublicByOrderId(orderId);
        gifts.forEach(this::attachImageUrl);
        return gifts;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<CarOrderGiftPublicVO> syncForStore(Long storeUserId, Long orderId,
                                                    StoreCarOrderGiftBatchSaveDTO dto) {
        requireStoreOrder(storeUserId, orderId, true);
        if (dto == null || dto.getItems() == null) throw new ServiceException("礼品清单不能为空");
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (StoreCarOrderGiftBatchSaveDTO.Item item : dto.getItems()) {
            if (item == null || item.getGiftId() == null || !ids.add(item.getGiftId())) throw new ServiceException("礼品不能重复选择");
            requireQuantity(item.getQuantity());
        }
        CarOrder order = distOrderMapper.selectByIdForUpdate(orderId);
        List<CarOrderGift> existing = carOrderGiftMapper.selectByOrderForUpdate(orderId);
        for (CarOrderGift record : existing) {
            if (STATUS_ISSUED.equals(record.getIssueStatus())) continue;
            StoreCarOrderGiftBatchSaveDTO.Item item = dto.getItems().stream().filter(x -> Objects.equals(x.getGiftId(), record.getGiftId())).findFirst().orElse(null);
            if (item == null) carOrderGiftMapper.deleteById(record.getId());
            else {
                if (item.getQuantity() > record.getQuantity()) requireEnabledGift(record.getGiftId());
                carOrderGiftMapper.update(null, new LambdaUpdateWrapper<CarOrderGift>().eq(CarOrderGift::getId, record.getId()).eq(CarOrderGift::getIssueStatus, STATUS_PENDING).set(CarOrderGift::getQuantity, item.getQuantity()).set(CarOrderGift::getUpdateBy, storeUserId.toString()));
            }
        }
        for (StoreCarOrderGiftBatchSaveDTO.Item item : dto.getItems()) {
            CarOrderGift record = carOrderGiftMapper.selectByOrderAndGiftForUpdate(orderId, item.getGiftId());
            if (record != null) continue;
            CarGift gift = requireEnabledGift(item.getGiftId());
            record = new CarOrderGift(); record.setOrderId(orderId); record.setGiftId(gift.getId()); copyGiftSnapshot(record, gift);
            record.setQuantity(item.getQuantity()); record.setIssueStatus(STATUS_PENDING);
            // BaseEntity 的 update_by 在建表时为非空字段，门店同步新增时必须显式写入操作人，不能依赖数据库默认值。
            record.setCreateBy(storeUserId.toString());
            record.setUpdateBy(storeUserId.toString());
            carOrderGiftMapper.insert(record);
        }
        return listPublicByOrderId(order.getId());
    }

    private CarOrder requireStoreOrder(Long storeUserId, Long orderId, boolean mutable) {
        DistUser user = distUserService.getById(storeUserId);
        if (user == null || user.getStoreId() == null || user.getRoleType() != DistUserRoleType.STORE || Boolean.TRUE.equals(user.getStatus())) throw new ServiceException("当前账号不是有效门店账号");
        DistStore store = distStoreService.getById(user.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) throw new ServiceException("门店不存在或已停用");
        CarOrder order = distOrderMapper.selectByIdForUpdate(orderId);
        if (order == null || !Objects.equals(order.getStoreId(), user.getStoreId())) throw new ServiceException("订单不存在或不属于当前门店");
        if (!"new_car".equals(order.getOrderType())) throw new ServiceException("仅新车订单支持配套礼品");
        if (mutable && CarOrderStatus.CANCELED.equals(order.getOrderStatus())) throw new ServiceException("订单已取消，不能设置礼品");
        return order;
    }


    /** 门店确认单笔待发放礼品；按订单、门店和 pending 状态条件更新，重复请求天然幂等。 */
    @Transactional(rollbackFor = Exception.class)
    public void issueForStore(Long storeUserId, Long giftId) {
        DistUser storeUser = distUserService.getById(storeUserId);
        if (storeUser == null || storeUser.getStoreId() == null
            || storeUser.getRoleType() != DistUserRoleType.STORE || Boolean.TRUE.equals(storeUser.getStatus())) {
            throw new ServiceException("当前账号不是有效门店账号");
        }
        DistStore store = distStoreService.getById(storeUser.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
        CarOrderGift record = giftId == null ? null : carOrderGiftMapper.selectByIdForUpdate(giftId);
        if (record == null) throw new ServiceException("订单礼品记录不存在");
        CarOrder order = distOrderMapper.selectByIdForUpdate(record.getOrderId());
        if (order == null || !Objects.equals(order.getStoreId(), storeUser.getStoreId())) {
            throw new ServiceException("订单礼品不存在或不属于当前门店");
        }
        if (!"new_car".equals(order.getOrderType())) throw new ServiceException("仅新车订单支持配套礼品");
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) throw new ServiceException("订单已取消，不能发放礼品");
        if (!STATUS_PENDING.equals(record.getIssueStatus())) throw new ServiceException("礼品已发放，不能重复发放");
        int rows = carOrderGiftMapper.update(null, new LambdaUpdateWrapper<CarOrderGift>()
            .eq(CarOrderGift::getId, giftId).eq(CarOrderGift::getOrderId, order.getId())
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
            .set(CarOrderGift::getIssueStatus, STATUS_ISSUED)
            .set(CarOrderGift::getIssuedTime, LocalDateTime.now())
            .set(CarOrderGift::getIssuedBySysUserId, storeUser.getSysUserId())
            .set(CarOrderGift::getIssuedByName, storeUser.getUsername())
            .set(CarOrderGift::getUpdateBy, storeUser.getUsername()));
        if (rows != 1) throw new ServiceException("礼品已由其他操作发放，请刷新后重试");
    }

    @Transactional(rollbackFor = Exception.class)
    public void add(CarOrderGiftSaveDTO saveDTO) {
        requireQuantity(saveDTO.getQuantity());
        CarOrder order = requireMutableOrder(saveDTO.getOrderId(), PERM_ADD);
        CarGift gift = requireEnabledGift(saveDTO.getGiftId());
        CarOrderGift existing = carOrderGiftMapper.selectByOrderAndGiftForUpdate(order.getId(), gift.getId());
        if (existing != null) {
            if (!STATUS_PENDING.equals(existing.getIssueStatus())) {
                throw new ServiceException("该礼品已发放，不能再次增加");
            }
            int mergedQuantity = mergeQuantity(existing.getQuantity(), saveDTO.getQuantity());
            String mergedRemark = mergeRemarks(existing.getRemark(), saveDTO.getRemark());
            int rows = carOrderGiftMapper.update(null, new LambdaUpdateWrapper<CarOrderGift>()
                .eq(CarOrderGift::getId, existing.getId())
                .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
                .set(CarOrderGift::getQuantity, mergedQuantity)
                .set(CarOrderGift::getRemark, mergedRemark)
                .set(CarOrderGift::getUpdateBy, SecurityUtils.getUsername()));
            if (rows != 1) {
                throw new ServiceException("礼品记录已由其他操作更新，请刷新后重试");
            }
            return;
        }

        CarOrderGift record = new CarOrderGift();
        record.setOrderId(order.getId());
        record.setGiftId(gift.getId());
        copyGiftSnapshot(record, gift);
        record.setQuantity(saveDTO.getQuantity());
        record.setIssueStatus(STATUS_PENDING);
        record.setRemark(trimToNull(saveDTO.getRemark()));
        record.setCreateBy(SecurityUtils.getUsername());
        if (carOrderGiftMapper.insert(record) != 1) {
            throw new ServiceException("新增订单礼品失败");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void edit(CarOrderGiftSaveDTO saveDTO) {
        if (saveDTO.getId() == null) {
            throw new ServiceException("订单礼品记录不能为空");
        }
        CarOrderGift initial = requireRecord(saveDTO.getId());
        if (!Objects.equals(initial.getOrderId(), saveDTO.getOrderId())) {
            throw new ServiceException("订单礼品创建后不能变更所属订单");
        }
        requireMutableOrder(initial.getOrderId(), PERM_EDIT);
        // 等待订单锁后重新锁定并读取记录，避免把并发发放前读取到的 pending 状态继续用于编辑。
        CarOrderGift existing = carOrderGiftMapper.selectByIdForUpdate(saveDTO.getId());
        if (existing == null || !Objects.equals(existing.getOrderId(), initial.getOrderId())) {
            throw new ServiceException("订单礼品记录不存在");
        }
        requirePending(existing);
        requireQuantity(saveDTO.getQuantity());

        if (!Objects.equals(existing.getGiftId(), saveDTO.getGiftId())) {
            mergeOrChangeGift(existing, saveDTO);
            return;
        }

        // 停用礼品可以减少待发放数量，但不能借编辑入口继续增加赠送数量。
        if (saveDTO.getQuantity() > existing.getQuantity()) {
            requireEnabledGift(existing.getGiftId());
        }
        LambdaUpdateWrapper<CarOrderGift> update = new LambdaUpdateWrapper<CarOrderGift>()
            .eq(CarOrderGift::getId, existing.getId())
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
            .set(CarOrderGift::getQuantity, saveDTO.getQuantity())
            .set(CarOrderGift::getRemark, trimToNull(saveDTO.getRemark()))
            .set(CarOrderGift::getUpdateBy, SecurityUtils.getUsername());
        int rows = carOrderGiftMapper.update(null, update);
        if (rows != 1) {
            throw new ServiceException("礼品记录已被发放或由其他操作更新，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long[] ids) {
        if (ids == null || ids.length == 0 || Arrays.stream(ids).anyMatch(id -> id == null)) {
            throw new ServiceException("请选择要删除的订单礼品");
        }
        List<Long> recordIds = Arrays.stream(ids).distinct().toList();
        List<CarOrderGift> records = carOrderGiftMapper.selectBatchIds(recordIds);
        if (records.size() != recordIds.size()) {
            throw new ServiceException("部分礼品记录不存在，请刷新后重试");
        }
        // 多订单批量删除按订单 ID 固定加锁顺序，降低两个反向批次互相等待形成死锁的概率。
        for (Long orderId : records.stream().map(CarOrderGift::getOrderId).distinct().sorted().toList()) {
            requireMutableOrder(orderId, PERM_REMOVE);
        }
        records.forEach(this::requirePending);
        int deleted = carOrderGiftMapper.delete(new LambdaQueryWrapper<CarOrderGift>()
            .in(CarOrderGift::getId, recordIds)
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING));
        if (deleted != recordIds.size()) {
            throw new ServiceException("删除订单礼品失败，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void issue(Long id, LocalDateTime issuedTime) {
        CarOrderGift record = requireRecord(id);
        CarOrderGiftBatchIssueDTO dto = new CarOrderGiftBatchIssueDTO();
        dto.setOrderId(record.getOrderId());
        dto.setIds(List.of(record.getId()));
        dto.setIssuedTime(issuedTime);
        issueBatch(dto);
    }

    @Transactional(rollbackFor = Exception.class)
    public void issueBatch(CarOrderGiftBatchIssueDTO issueDTO) {
        if (issueDTO == null || issueDTO.getOrderId() == null || issueDTO.getIds() == null
            || issueDTO.getIds().isEmpty()) {
            throw new ServiceException("请选择待发放礼品");
        }
        requireMutableOrder(issueDTO.getOrderId(), PERM_ISSUE);
        List<Long> ids = new LinkedHashSet<>(issueDTO.getIds()).stream()
            .filter(Objects::nonNull)
            .toList();
        if (ids.isEmpty()) {
            throw new ServiceException("请选择待发放礼品");
        }
        List<CarOrderGift> records = carOrderGiftMapper.selectList(new LambdaQueryWrapper<CarOrderGift>()
            .in(CarOrderGift::getId, ids)
            .eq(CarOrderGift::getOrderId, issueDTO.getOrderId()));
        if (records.size() != ids.size()) {
            throw new ServiceException("批量发放只能选择同一订单的有效礼品记录");
        }
        records.forEach(this::requirePending);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime issuedTime = issueDTO.getIssuedTime() == null ? now : issueDTO.getIssuedTime();
        if (issuedTime.isAfter(now)) {
            throw new ServiceException("发放时间不能晚于当前时间");
        }
        String operatorName = SecurityUtils.getUsername();
        Long operatorId = SecurityUtils.getUserId();
        int rows = carOrderGiftMapper.update(null, new LambdaUpdateWrapper<CarOrderGift>()
            .in(CarOrderGift::getId, ids)
            .eq(CarOrderGift::getOrderId, issueDTO.getOrderId())
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
            .set(CarOrderGift::getIssueStatus, STATUS_ISSUED)
            .set(CarOrderGift::getIssuedTime, issuedTime)
            .set(CarOrderGift::getIssuedBySysUserId, operatorId)
            .set(CarOrderGift::getIssuedByName, operatorName)
            .set(CarOrderGift::getUpdateBy, operatorName));
        if (rows != ids.size()) {
            throw new ServiceException("部分礼品已由其他操作发放，请刷新后重试");
        }
    }

    private CarOrder requireMutableOrder(Long orderId, String requiredPermission) {
        if (orderId == null) {
            throw new ServiceException("购车订单不能为空");
        }
        // 订单取消会更新同一行；加锁后重新读取状态，避免先检查后取消的竞态窗口。
        CarOrder order = distOrderMapper.selectByIdForUpdate(orderId);
        if (order == null) {
            throw new ServiceException("订单不存在");
        }
        // 数据范围校验必须发生在锁内，避免经办人变更夹在权限检查和礼品写入之间。
        orderService.assertAdminOrderAccessible(orderId, requiredPermission);
        if (!"new_car".equals(order.getOrderType())) {
            throw new ServiceException("仅新车订单支持配套礼品");
        }
        if (CarOrderStatus.CANCELED.equals(order.getOrderStatus())) {
            throw new ServiceException("订单已取消，礼品记录仅供历史查看，不能继续维护或发放");
        }
        return order;
    }

    private CarOrderGift requireRecord(Long id) {
        CarOrderGift record = id == null ? null : carOrderGiftMapper.selectById(id);
        if (record == null) {
            throw new ServiceException("订单礼品记录不存在");
        }
        return record;
    }

    private void requirePending(CarOrderGift record) {
        if (!STATUS_PENDING.equals(record.getIssueStatus())) {
            throw new ServiceException("已发放礼品不能修改、删除或重复发放");
        }
    }

    private CarGift requireEnabledGift(Long giftId) {
        // 新增和礼品库停用/删除统一锁定礼品行，保证“启用后新增”与目录状态变更串行化。
        CarGift gift = giftId == null ? null : carGiftMapper.selectByIdForUpdate(giftId);
        if (gift == null) {
            throw new ServiceException("礼品不存在");
        }
        if (!CarGiftService.STATUS_ENABLED.equals(gift.getStatus())) {
            throw new ServiceException("礼品已停用，不能新增到订单");
        }
        return gift;
    }

    private void copyGiftSnapshot(CarOrderGift record, CarGift gift) {
        record.setGiftNameSnapshot(gift.getGiftName());
        record.setGiftImageObjectKeySnapshot(gift.getImageObjectKey());
        record.setSpecificationSnapshot(gift.getSpecification());
        record.setUnitSnapshot(gift.getUnit());
        record.setReferencePriceCentsSnapshot(gift.getReferencePriceCents());
    }

    private void attachImageUrl(CarOrderGiftPublicVO gift) {
        gift.setGiftImage(buildPublicImageUrl(gift.getGiftImageObjectKey()));
    }

    private void attachImageUrl(CarOrderGiftManageVO gift) {
        gift.setGiftImage(buildPublicImageUrl(gift.getGiftImageObjectKey()));
    }

    private String buildPublicImageUrl(String objectKey) {
        String normalized = trimToNull(objectKey);
        if (normalized == null) {
            return null;
        }
        if (objectStorageService == null) {
            return normalized;
        }
        try {
            return objectStorageService.buildPublicObjectUrl(normalized);
        } catch (ServiceException exception) {
            // 礼品图片失效时仍应返回其余订单礼品数据。
            return null;
        }
    }

    private void requireQuantity(Integer quantity) {
        if (quantity == null || quantity < 1) {
            throw new ServiceException("赠送数量必须大于0");
        }
        if (quantity > MAX_QUANTITY) {
            throw new ServiceException("赠送数量不能超过9999");
        }
    }

    private void mergeOrChangeGift(CarOrderGift existing, CarOrderGiftSaveDTO saveDTO) {
        CarGift gift = requireEnabledGift(saveDTO.getGiftId());
        CarOrderGift target = carOrderGiftMapper.selectByOrderAndGiftForUpdate(existing.getOrderId(), gift.getId());
        if (target == null) {
            LambdaUpdateWrapper<CarOrderGift> update = new LambdaUpdateWrapper<CarOrderGift>()
                .eq(CarOrderGift::getId, existing.getId())
                .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
                .set(CarOrderGift::getGiftId, gift.getId())
                .set(CarOrderGift::getGiftNameSnapshot, gift.getGiftName())
                // 显式写入 null，确保新礼品没有图片或规格时不会残留旧礼品快照。
                .set(CarOrderGift::getGiftImageObjectKeySnapshot, gift.getImageObjectKey())
                .set(CarOrderGift::getSpecificationSnapshot, gift.getSpecification())
                .set(CarOrderGift::getUnitSnapshot, gift.getUnit())
                .set(CarOrderGift::getReferencePriceCentsSnapshot, gift.getReferencePriceCents())
                .set(CarOrderGift::getQuantity, saveDTO.getQuantity())
                .set(CarOrderGift::getRemark, trimToNull(saveDTO.getRemark()))
                .set(CarOrderGift::getUpdateBy, SecurityUtils.getUsername());
            if (carOrderGiftMapper.update(null, update) != 1) {
                throw new ServiceException("礼品记录已被发放或由其他操作更新，请刷新后重试");
            }
            return;
        }
        if (!STATUS_PENDING.equals(target.getIssueStatus())) {
            throw new ServiceException("目标礼品已发放，不能合并");
        }

        int mergedQuantity = mergeQuantity(target.getQuantity(), saveDTO.getQuantity());
        String mergedRemark = mergeRemarks(target.getRemark(), saveDTO.getRemark());
        int updated = carOrderGiftMapper.update(null, new LambdaUpdateWrapper<CarOrderGift>()
            .eq(CarOrderGift::getId, target.getId())
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING)
            .set(CarOrderGift::getQuantity, mergedQuantity)
            .set(CarOrderGift::getRemark, mergedRemark)
            .set(CarOrderGift::getUpdateBy, SecurityUtils.getUsername()));
        if (updated != 1) {
            throw new ServiceException("目标礼品已被发放或由其他操作更新，请刷新后重试");
        }
        int deleted = carOrderGiftMapper.delete(new LambdaQueryWrapper<CarOrderGift>()
            .eq(CarOrderGift::getId, existing.getId())
            .eq(CarOrderGift::getIssueStatus, STATUS_PENDING));
        if (deleted != 1) {
            throw new ServiceException("原礼品记录已被其他操作更新，请刷新后重试");
        }
    }

    private int mergeQuantity(Integer currentQuantity, Integer addedQuantity) {
        long merged = (long) Objects.requireNonNullElse(currentQuantity, 0) + addedQuantity;
        if (merged > MAX_QUANTITY) {
            throw new ServiceException("同一礼品累计赠送数量不能超过9999");
        }
        return (int) merged;
    }

    private String mergeRemarks(String existingRemark, String addedRemark) {
        String existing = trimToNull(existingRemark);
        String added = trimToNull(addedRemark);
        if (existing == null) {
            return added;
        }
        if (added == null) {
            return existing;
        }
        String merged = existing + "\n" + added;
        if (merged.length() > MAX_REMARK_LENGTH) {
            throw new ServiceException("合并后的后台备注不能超过500个字符");
        }
        return merged;
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
