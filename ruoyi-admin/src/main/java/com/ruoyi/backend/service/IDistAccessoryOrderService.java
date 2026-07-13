package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.DistAccessoryOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 配件订单服务。
 *
 * <p>订单状态与配件目录的上架状态相互独立。订单状态文本仅用于兼容既有调用方，
 * 新接口应优先使用原始状态编码在前端完成文案映射。</p>
 *
 * @author author
 * @since 2026-07-02
 */
public interface IDistAccessoryOrderService extends IService<DistAccessoryOrder> {

    /** @param userId 用户主键 @return 当前未完成配件订单数量 */
    long countPendingByUserId(Long userId);

    /** @param status 订单状态编码 @return 是否属于已取消的终态 */
    boolean isCancelledStatus(Integer status);

    /** @param status 原始订单状态编码 @return 对应状态文本；仅供历史调用方兼容 */
    String resolveStatusText(Integer status);
}
