package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderCreateVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderFinishVO;
import com.ruoyi.backend.entity.dto.ChargingOrderCreateDTO;
import com.ruoyi.backend.entity.dto.ChargingOrderReviewDTO;

/**
 * <p>
 * 充电订单表 服务类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface IDistChargingOrderService extends IService<DistChargingOrder> {

    /**
     * 查询 App 当前用户的历史充电订单。
     *
     * @param userId 当前 App 用户ID
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 历史订单分页
     */
    IPage<AppChargingOrderHistoryVO> listAppHistory(Long userId, Integer pageNum, Integer pageSize);

    /**
     * 查询 App 当前用户的充电订单详情。
     *
     * @param userId 当前 App 用户ID
     * @param orderId 充电订单ID
     * @return 充电订单详情
     */
    AppChargingOrderDetailVO getAppDetail(Long userId, Long orderId);

    /**
     * 创建并启动一笔充电订单，同时将对应充电桩占用。
     *
     * @param userId 当前 App 用户
     * @param dto 站点和充电桩
     * @return 新订单的主键与业务单号
     */
    AppChargingOrderCreateVO createAppOrder(Long userId, ChargingOrderCreateDTO dto);

    /**
     * 发起结束当前用户的充电订单。设备交易仍活跃时先下发 OCPP 远程停止指令，
     * 已收到设备终态报文时直接完成结算。
     */
    AppChargingOrderFinishVO finishAppOrder(Long userId, Long orderId);

    /** 收到桩端 StopTransaction 后，按终态计量快照自动完成订单结算。 */
    void finishDeviceStoppedOrder(Long orderId);

    void reviewAppOrder(Long userId, Long orderId, ChargingOrderReviewDTO dto);
}
