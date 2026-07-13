package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;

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
}
