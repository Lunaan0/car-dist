package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.vo.AppChargingOrderDetailVO;
import com.ruoyi.backend.entity.vo.AppChargingOrderHistoryVO;
import com.ruoyi.backend.mapper.DistChargingOrderMapper;
import com.ruoyi.backend.service.IDistChargingOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.common.exception.ServiceException;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 充电订单表 服务实现类
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@Service
public class DistChargingOrderServiceImpl extends ServiceImpl<DistChargingOrderMapper, DistChargingOrder> implements IDistChargingOrderService {

    @Override
    public IPage<AppChargingOrderHistoryVO> listAppHistory(Long userId, Integer pageNum, Integer pageSize) {
        int current = pageNum != null && pageNum > 0 ? pageNum : 1;
        int size = pageSize != null && pageSize > 0 ? pageSize : 10;
        Page<AppChargingOrderHistoryVO> page = new Page<>(current, size);
        if (userId == null) {
            return page;
        }
        return baseMapper.selectAppHistoryPage(page, userId);
    }

    @Override
    public AppChargingOrderDetailVO getAppDetail(Long userId, Long orderId) {
        if (userId == null) {
            throw new ServiceException("请先登录后再查询充电订单详情");
        }
        if (orderId == null) {
            throw new ServiceException("充电订单ID不能为空");
        }
        AppChargingOrderDetailVO detail = baseMapper.selectAppDetail(orderId, userId);
        if (detail == null) {
            throw new ServiceException("充电订单不存在或无权查看");
        }
        return detail;
    }
}
