package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.RescueOrderCreateDTO;
import com.ruoyi.backend.entity.vo.AppRescueVO;

import java.util.List;

/**
 * App 道路救援服务。
 * 对外只暴露裁剪后的 VO，避免 controller 直接处理实体或展示逻辑。
 */
public interface AppRescueService {

    /**
     * 查询 App 可下单的道路救援服务项目。
     *
     * @return 启用服务的原始起步价、单价和描述
     */
    List<AppRescueVO.ServiceItemVO> listServices();

    /**
     * 以当前 App 用户身份创建道路救援订单。
     *
     * <p>联系人信息可以不传，服务层会使用当前用户资料兜底；故障描述与定位信息按下单 DTO 原样传递。</p>
     *
     * @param distUserId 当前登录用户主键
     * @param dto 救援下单内容
     * @return 已创建订单的原始状态与金额
     */
    AppRescueVO.OrderCreateVO createOrder(Long distUserId, RescueOrderCreateDTO dto);

    /**
     * 查询当前用户自己的救援订单。
     *
     * @param distUserId 当前登录用户主键
     * @return 救援订单列表
     */
    List<AppRescueVO.OrderListItemVO> listOrders(Long distUserId);

    /**
     * 查询当前用户有权访问的救援订单及进度记录。
     *
     * @param distUserId 当前登录用户主键
     * @param orderId 救援订单主键
     * @return 订单详情及进度明细
     */
    AppRescueVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId);
}
