package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistRescueOrder;
import com.ruoyi.backend.entity.domain.DistRescueOrderProgress;
import com.baomidou.mybatisplus.extension.service.IService;

import java.math.BigDecimal;
import java.util.List;

/**
 * 道路救援订单服务。
 *
 * <p>创建订单时记录服务项目、故障描述和定位快照；查询接口按当前 App 用户隔离，
 * 避免通过订单主键跨账号查看救援地址和联系方式。</p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistRescueOrderService extends IService<DistRescueOrder> {

    /**
     * App 端创建道路救援订单。
     *
     * @param distUserId 当前 App 用户主键
     * @param contactName 联系人姓名
     * @param contactPhone 联系电话
     * @param serviceId 救援服务主键
     * @param faultDesc 故障描述
     * @param longitude 现场经度
     * @param latitude 现场纬度
     * @param fullAddress 现场详细地址
     * @return 已创建的订单实体
     */
    DistRescueOrder createAppOrder(Long distUserId,
                                   String contactName,
                                   String contactPhone,
                                   Long serviceId,
                                   String faultDesc,
                                   BigDecimal longitude,
                                   BigDecimal latitude,
                                   String fullAddress);

    /**
     * 查询当前 App 用户自己的救援订单。
     */
    List<DistRescueOrder> listAppOrders(Long distUserId);

    /**
     * 查询订单状态流转产生的进度记录。进度写入由救援订单聚合统一维护。
     */
    List<DistRescueOrderProgress> listOrderProgress(Long orderId);

    /**
     * 查询当前 App 用户自己的救援订单详情。
     */
    DistRescueOrder getAppOrderDetail(Long distUserId, Long orderId);

    /**
     * 指派技师但不改变订单已有的门店归属快照。
     * 技师可以独立接单，门店业绩和可见范围始终以订单来源写入的 storeId 为准。
     */
    void assignTechnician(Long orderId, Long technicianId);

    /**
     * 技师自主抢单：在一次条件更新中同时写入承接技师并推进至“赶来中”。
     * 这样车主取消与技师接单并发时只能有一个操作成功，避免已接单订单被取消。
     */
    void claimAndAcceptByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName);

    void acceptByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName);

    void startByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName);

    /** 技师确认道路救援完成时，可同时保存非必填的完工图片和备注。 */
    void completeByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName,
                              String completionImages, String completionRemark);

    /** 保留内部旧调用的无凭证完成方式，避免非 App 入口的既有流程受影响。 */
    default void completeByTechnician(Long orderId, Long technicianId, Long operatorId, String operatorName) {
        completeByTechnician(orderId, technicianId, operatorId, operatorName, null, null);
    }

    void completeFromAfterSale(Long orderId, String operatorName);

    /** 后台按统一状态机推进一个节点，并复用救援进度和订单通知链路。 */
    DistRescueOrder advanceFromAdmin(Long orderId, Long operatorId, String operatorName);

    /** 门店按读取到的旧状态严格推进一个节点，避免并发操作造成状态越级。 */
    DistRescueOrder advanceFromStore(Long orderId, String expectedStatus, Long operatorId, String operatorName);

    void cancelAppOrder(Long distUserId, Long orderId, String reason);

    void cancelFromAfterSale(Long orderId, String reason);

    /** 门店专用取消入口：仅允许待确认且尚未指派技师的订单。 */
    void cancelFromStore(Long orderId, String reason);

    boolean isCompletedStatus(String status);

    /** @param status 订单状态编码 @return 是否属于已取消的终态 */
    boolean isCancelledStatus(String status);
}
