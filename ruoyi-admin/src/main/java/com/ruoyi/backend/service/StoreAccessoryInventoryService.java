package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.domain.DistAccessoryOrderItem;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistStoreAccessoryInventory;
import com.ruoyi.backend.entity.domain.DistStoreAccessoryInventoryFlow;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryAdjustDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryQueryDTO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryFlowVO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.mapper.DistAccessoryMapper;
import com.ruoyi.backend.mapper.DistStoreAccessoryInventoryFlowMapper;
import com.ruoyi.backend.mapper.DistStoreAccessoryInventoryMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * 门店配件库存服务。
 *
 * <p>总部配件库存决定商城下单是否成功；本服务管理的是门店内部库存台账。订单创建时本服务只会
 * 扣减门店现有的部分库存，绝不因门店库存不足阻断订单。</p>
 */
@Service
@RequiredArgsConstructor
public class StoreAccessoryInventoryService {

    private static final String FLOW_INBOUND = "INBOUND";
    private static final String FLOW_OUTBOUND = "OUTBOUND";
    private static final String FLOW_STOCKTAKE = "STOCKTAKE";
    private static final String FLOW_ORDER_DEDUCT = "ORDER_DEDUCT";
    private static final String FLOW_ORDER_CANCEL_RESTORE = "ORDER_CANCEL_RESTORE";
    private static final String SYSTEM_ORDER_OPERATOR = "系统订单";

    private final DistStoreAccessoryInventoryMapper inventoryMapper;
    private final DistStoreAccessoryInventoryFlowMapper inventoryFlowMapper;
    private final DistAccessoryMapper accessoryMapper;
    private final IDistStoreService distStoreService;
    private final IDistUserService distUserService;

    /** 查询指定门店的全部配件库存；尚未建库存行的配件按零库存返回。 */
    public IPage<StoreAccessoryInventoryVO> listInventory(Long storeId, StoreAccessoryInventoryQueryDTO queryDTO) {
        requireExistingStore(storeId);
        StoreAccessoryInventoryQueryDTO query = queryDTO == null ? new StoreAccessoryInventoryQueryDTO() : queryDTO;
        Page<StoreAccessoryInventoryVO> page = new Page<>(
            PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 20, 100));
        return inventoryMapper.selectInventoryPage(page, storeId, trimToNull(query.getAccessoryName()), query.getCategoryType());
    }

    /** 查询指定门店的库存流水。 */
    public IPage<StoreAccessoryInventoryFlowVO> listFlows(Long storeId, Long accessoryId,
                                                           StoreAccessoryInventoryQueryDTO queryDTO) {
        requireActiveStore(storeId);
        StoreAccessoryInventoryQueryDTO query = queryDTO == null ? new StoreAccessoryInventoryQueryDTO() : queryDTO;
        Page<StoreAccessoryInventoryFlowVO> page = new Page<>(
            PageUtils.normalizePageNum(query.getPageNum()),
            PageUtils.normalizePageSize(query.getPageSize(), 20, 100));
        return inventoryFlowMapper.selectFlowPage(page, storeId, accessoryId, normalizeFlowType(query.getFlowType()));
    }

    /** 门店 App 只能维护当前登录账号所归属门店的库存。 */
    public IPage<StoreAccessoryInventoryVO> listInventoryForStoreUser(Long storeUserId,
                                                                        StoreAccessoryInventoryQueryDTO queryDTO) {
        return listInventory(requireStoreUserStoreId(storeUserId), queryDTO);
    }

    /** 门店 App 只能查看当前登录账号所归属门店的库存流水。 */
    public IPage<StoreAccessoryInventoryFlowVO> listFlowsForStoreUser(Long storeUserId, Long accessoryId,
                                                                        StoreAccessoryInventoryQueryDTO queryDTO) {
        return listFlows(requireStoreUserStoreId(storeUserId), accessoryId, queryDTO);
    }

    /** 门店 App 发起人工入库、出库或盘点。 */
    @Transactional(rollbackFor = Exception.class)
    public void adjustForStoreUser(Long storeUserId, Long accessoryId, StoreAccessoryInventoryAdjustDTO adjustDTO) {
        DistUser storeUser = requireStoreUser(storeUserId);
        adjust(storeUser.getStoreId(), accessoryId, adjustDTO, resolveOperatorName(storeUser));
    }

    /** 总部后台按明确门店 ID 发起人工入库、出库或盘点。 */
    @Transactional(rollbackFor = Exception.class)
    public void adjustForAdmin(Long storeId, Long accessoryId, StoreAccessoryInventoryAdjustDTO adjustDTO) {
        adjust(storeId, accessoryId, adjustDTO, SecurityUtils.getUsername());
    }

    /**
     * 创建配件订单时扣减门店库存，并返回实际扣减量。
     *
     * <p>该方法不校验门店库存是否充足，而是按 {@code min(当前库存, 下单数量)} 扣减。调用方将返回值
     * 保存到订单明细，后续取消订单时必须只回补这一部分。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public int deductForOrder(Long storeId, DistAccessoryOrderItem orderItem) {
        if (orderItem == null || orderItem.getAccessoryId() == null || orderItem.getQuantity() == null
            || orderItem.getQuantity() < 1 || orderItem.getOrderId() == null || orderItem.getId() == null) {
            throw new ServiceException("订单配件明细不完整，无法扣减门店库存");
        }
        // 正常创建订单只能使用启用门店。调用方已在结算前校验一次，这里再次校验是为了让
        // 库存服务自身也保持门店有效性的业务边界；取消回补则保留单独的历史兼容规则。
        requireActiveStore(storeId);
        DistStoreAccessoryInventory inventory = lockInventory(storeId, orderItem.getAccessoryId(), SYSTEM_ORDER_OPERATOR);
        int beforeStock = nonNegative(inventory.getStock());
        int deductedQuantity = Math.min(beforeStock, orderItem.getQuantity());
        int afterStock = beforeStock - deductedQuantity;
        if (inventoryMapper.updateStock(inventory.getId(), afterStock, SYSTEM_ORDER_OPERATOR) != 1) {
            throw new ServiceException("门店配件库存扣减失败，请稍后重试");
        }
        insertFlow(storeId, orderItem.getAccessoryId(), orderItem.getAccessoryName(), FLOW_ORDER_DEDUCT,
            -deductedQuantity, beforeStock, afterStock,
            deductedQuantity == 0 ? "配件订单创建，门店库存不足未扣减" : "配件订单创建扣减门店库存",
            SYSTEM_ORDER_OPERATOR, orderItem.getOrderId(), orderItem.getId());
        return deductedQuantity;
    }

    /**
     * 待付款配件订单取消时归还本次实际扣减的门店库存。
     *
     * <p>历史订单新增字段默认为0，直接跳过，保证上线后不会因取消历史订单凭空增加门店库存。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void restoreForCanceledOrder(Long storeId, DistAccessoryOrderItem orderItem) {
        if (orderItem == null || orderItem.getStoreDeductedQuantity() == null || orderItem.getStoreDeductedQuantity() <= 0) {
            return;
        }
        if (orderItem.getAccessoryId() == null || orderItem.getOrderId() == null || orderItem.getId() == null) {
            throw new ServiceException("订单配件明细不完整，无法回补门店库存");
        }
        requireExistingStore(storeId);
        DistStoreAccessoryInventory inventory = lockInventory(storeId, orderItem.getAccessoryId(), SYSTEM_ORDER_OPERATOR);
        int beforeStock = nonNegative(inventory.getStock());
        int restoreQuantity = orderItem.getStoreDeductedQuantity();
        int afterStock;
        try {
            afterStock = Math.addExact(beforeStock, restoreQuantity);
        } catch (ArithmeticException exception) {
            throw new ServiceException("门店配件库存回补超过允许范围");
        }
        if (inventoryMapper.updateStock(inventory.getId(), afterStock, SYSTEM_ORDER_OPERATOR) != 1) {
            throw new ServiceException("门店配件库存回补失败，请稍后重试");
        }
        insertFlow(storeId, orderItem.getAccessoryId(), orderItem.getAccessoryName(), FLOW_ORDER_CANCEL_RESTORE,
            restoreQuantity, beforeStock, afterStock, "待付款配件订单取消回补门店库存",
            SYSTEM_ORDER_OPERATOR, orderItem.getOrderId(), orderItem.getId());
    }

    private void adjust(Long storeId, Long accessoryId, StoreAccessoryInventoryAdjustDTO adjustDTO, String operatorName) {
        requireActiveStore(storeId);
        DistAccessory accessory = requireAccessory(accessoryId);
        if (adjustDTO == null) {
            throw new ServiceException("库存调整参数不能为空");
        }
        String operationType = normalizeOperationType(adjustDTO.getOperationType());
        int quantity = requireQuantity(adjustDTO.getQuantity(), operationType);
        String reason = trimToNull(adjustDTO.getReason());
        // 调整原因是选填项；流水表字段为非空，未填写时统一保存为空字符串。
        reason = reason == null ? "" : reason;

        String normalizedOperatorName = StringUtils.hasText(operatorName) ? operatorName : "系统管理员";
        DistStoreAccessoryInventory inventory = lockInventory(storeId, accessoryId, normalizedOperatorName);
        int beforeStock = nonNegative(inventory.getStock());
        int afterStock;
        int changeQuantity;
        switch (operationType) {
            case FLOW_INBOUND -> {
                afterStock = addStock(beforeStock, quantity);
                changeQuantity = quantity;
            }
            case FLOW_OUTBOUND -> {
                if (beforeStock < quantity) {
                    throw new ServiceException("门店配件库存不足，不能出库");
                }
                afterStock = beforeStock - quantity;
                changeQuantity = -quantity;
            }
            case FLOW_STOCKTAKE -> {
                afterStock = quantity;
                changeQuantity = afterStock - beforeStock;
            }
            default -> throw new ServiceException("库存调整方式不合法");
        }
        if (inventoryMapper.updateStock(inventory.getId(), afterStock, normalizedOperatorName) != 1) {
            throw new ServiceException("门店配件库存调整失败，请稍后重试");
        }
        insertFlow(storeId, accessoryId, accessory.getAccessoryName(), operationType, changeQuantity,
            beforeStock, afterStock, reason, normalizedOperatorName, null, null);
    }

    private DistStoreAccessoryInventory lockInventory(Long storeId, Long accessoryId, String operatorName) {
        inventoryMapper.ensureInventoryRow(storeId, accessoryId, operatorName);
        DistStoreAccessoryInventory inventory = inventoryMapper.selectForUpdate(storeId, accessoryId);
        if (inventory == null) {
            throw new ServiceException("门店配件库存初始化失败，请稍后重试");
        }
        return inventory;
    }

    private void insertFlow(Long storeId, Long accessoryId, String accessoryName, String flowType,
                            int changeQuantity, int beforeStock, int afterStock, String reason,
                            String operatorName, Long orderId, Long orderItemId) {
        DistStoreAccessoryInventoryFlow flow = new DistStoreAccessoryInventoryFlow()
            .setStoreId(storeId)
            .setAccessoryId(accessoryId)
            .setAccessoryName(accessoryName)
            .setFlowType(flowType)
            .setChangeQuantity(changeQuantity)
            .setBeforeStock(beforeStock)
            .setAfterStock(afterStock)
            .setReason(reason)
            .setOperatorName(operatorName)
            .setOrderId(orderId)
            .setOrderItemId(orderItemId)
            .setCreateTime(LocalDateTime.now());
        if (inventoryFlowMapper.insert(flow) != 1) {
            throw new ServiceException("门店配件库存流水记录失败");
        }
    }

    private DistAccessory requireAccessory(Long accessoryId) {
        if (accessoryId == null) {
            throw new ServiceException("配件ID不能为空");
        }
        DistAccessory accessory = accessoryMapper.selectById(accessoryId);
        if (accessory == null) {
            throw new ServiceException("配件不存在");
        }
        return accessory;
    }

    private DistUser requireStoreUser(Long storeUserId) {
        DistUser storeUser = distUserService.getById(storeUserId);
        if (storeUser == null || storeUser.getStoreId() == null || storeUser.getRoleType() != DistUserRoleType.STORE
            || Boolean.TRUE.equals(storeUser.getStatus())) {
            throw new ServiceException("当前账号不是有效门店账号，不能维护门店配件库存");
        }
        requireActiveStore(storeUser.getStoreId());
        return storeUser;
    }

    private Long requireStoreUserStoreId(Long storeUserId) {
        return requireStoreUser(storeUserId).getStoreId();
    }

    private void requireActiveStore(Long storeId) {
        DistStore store = requireExistingStore(storeId);
        if (!"0".equals(store.getStatus())) {
            throw new ServiceException("门店不存在或已停用");
        }
    }

    /**
     * 订单取消属于历史订单收尾，即使门店后来停用也必须能够回补它在下单时扣掉的库存。
     * 因此系统回补只校验门店记录存在；门店 App 和总部人工调整仍必须要求门店处于启用状态。
     */
    private DistStore requireExistingStore(Long storeId) {
        if (storeId == null) {
            throw new ServiceException("门店ID不能为空");
        }
        DistStore store = distStoreService.getById(storeId);
        if (store == null) {
            throw new ServiceException("门店不存在");
        }
        return store;
    }

    private String normalizeOperationType(String operationType) {
        String normalized = trimToNull(operationType);
        if (normalized == null) {
            throw new ServiceException("请选择库存调整方式");
        }
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!FLOW_INBOUND.equals(normalized) && !FLOW_OUTBOUND.equals(normalized) && !FLOW_STOCKTAKE.equals(normalized)) {
            throw new ServiceException("库存调整方式不合法");
        }
        return normalized;
    }

    /**
     * 库存流水类型由服务端固定枚举，查询时也不接受任意字符串，避免前端把无效筛选条件
     * 悄悄转成空列表而掩盖参数错误。
     */
    private String normalizeFlowType(String flowType) {
        String normalized = trimToNull(flowType);
        if (normalized == null) {
            return null;
        }
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!FLOW_INBOUND.equals(normalized) && !FLOW_OUTBOUND.equals(normalized)
            && !FLOW_STOCKTAKE.equals(normalized) && !FLOW_ORDER_DEDUCT.equals(normalized)
            && !FLOW_ORDER_CANCEL_RESTORE.equals(normalized)) {
            throw new ServiceException("库存流水类型不合法");
        }
        return normalized;
    }

    private int requireQuantity(Integer quantity, String operationType) {
        if (quantity == null || quantity < 0 || (!FLOW_STOCKTAKE.equals(operationType) && quantity == 0)) {
            throw new ServiceException(FLOW_STOCKTAKE.equals(operationType) ? "盘点库存不能小于0" : "调整数量必须大于0");
        }
        return quantity;
    }

    private int addStock(int beforeStock, int quantity) {
        try {
            return Math.addExact(beforeStock, quantity);
        } catch (ArithmeticException exception) {
            throw new ServiceException("门店配件库存超过允许范围");
        }
    }

    private int nonNegative(Integer stock) {
        return stock == null ? 0 : Math.max(stock, 0);
    }

    private String resolveOperatorName(DistUser user) {
        return StringUtils.hasText(user.getUsername()) ? user.getUsername() : "门店用户" + user.getId();
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
