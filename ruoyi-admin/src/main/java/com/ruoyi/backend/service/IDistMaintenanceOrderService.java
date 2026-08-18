package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistMaintenanceOrder;
import com.ruoyi.backend.entity.domain.DistMaintenanceOrderItem;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;

import java.util.List;
import java.util.Collection;
import java.util.Map;

/**
 * 上门维保预约订单服务。
 *
 * <p>App 用户只能操作自己的订单。订单金额、服务项目和预约信息在创建时固化，
 * 后续服务项目价格变化不应反向影响已创建订单。</p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistMaintenanceOrderService extends IService<DistMaintenanceOrder> {

    /**
     * App 端创建上门维保订单。
     * 联系人信息允许缺省，服务层负责最终校验和落库兜底。
     *
     * @param distUserId 当前 App 用户主键
     * @param contactName 联系人姓名
     * @param contactPhone 联系电话
     * @param dto 预约时间、地址及服务项目
     * @return 已创建的订单实体
     */
    DistMaintenanceOrder createAppOrder(Long distUserId, String contactName, String contactPhone, MaintenanceOrderDTO dto);

    /**
     * 查询当前 App 用户自己的维保订单。
     */
    List<DistMaintenanceOrder> listAppOrders(Long distUserId);

    /**
     * 查询当前 App 用户自己的维保订单详情。
     */
    DistMaintenanceOrder getAppOrderDetail(Long distUserId, Long orderId);

    List<DistMaintenanceOrderItem> listOrderItems(Long orderId);

    /** 批量查询并按订单 ID 分组，供 App、技师和后台列表装配时避免 N+1。 */
    Map<Long, List<DistMaintenanceOrderItem>> listOrderItems(Collection<Long> orderIds);

    /**
     * 指派技师但不改变订单已有的门店归属快照。
     * 技师可以独立接单，门店业绩和可见范围始终以订单来源写入的 storeId 为准。
     */
    void assignTechnician(Long orderId, Long technicianId);

    void acceptByTechnician(Long orderId, Long technicianId);

    void startByTechnician(Long orderId, Long technicianId);

    /**
     * 仅承接该订单的技师可将服务中的维保订单确认为已完成。
     */
    /**
     * 仅承接该订单的技师可确认完成，并可附带非必填的完工图片和备注。
     */
    void completeByTechnician(Long orderId, Long technicianId, String completionImages, String completionRemark);

    /** 保留内部旧调用的无凭证完成方式，避免非 App 入口的既有流程受影响。 */
    default void completeByTechnician(Long orderId, Long technicianId) {
        completeByTechnician(orderId, technicianId, null, null);
    }

    void completeFromAfterSale(Long orderId);

    /**
     * 后台按统一状态机推进一个节点，并复用技师履约链路的通知与完工结算副作用。
     * 后台推进状态 1 到状态 2 时不受预约时间限制，由管理员承担人工确认责任。
     */
    DistMaintenanceOrder advanceFromAdmin(Long orderId);

    void cancelAppOrder(Long distUserId, Long orderId, String reason);

    void cancelFromAfterSale(Long orderId, String reason);

    /**
     * 将已接单且已到预约开始时间的订单推进至服务中。
     */
    void refreshDueOrderStatuses();

    /**
     * 查询已完成但尚未付款的维保订单数量，用于限制继续预约。
     */
    long countCompletedUnpaidByUserId(Long userId);

    boolean isCompletedStatus(String status);

    /** @param userId 用户主键 @return 当前未完成维保订单数量 */
    long countPendingByUserId(Long userId);

    /** @param status 订单状态编码 @return 是否属于已取消的终态 */
    boolean isCancelledStatus(String status);

    /** @param status 原始订单状态编码 @return 对应状态文本；仅供历史调用方兼容 */
    String resolveStatusText(String status);
}
