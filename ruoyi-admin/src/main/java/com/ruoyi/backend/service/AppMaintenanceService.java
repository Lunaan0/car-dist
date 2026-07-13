package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.MaintenanceOrderDTO;
import com.ruoyi.backend.entity.vo.AppMaintenanceVO;

import java.util.List;

/**
 * App 上门维保服务。
 * controller 只负责收参与转发，当前用户校验、默认值兜底、VO 组装统一放在这里处理。
 */
public interface AppMaintenanceService {

    /**
     * 查询可下单的上门维保服务项目。
     *
     * @return 启用服务项目的原始价格、时长和描述
     */
    List<AppMaintenanceVO.ServiceItemVO> listServices();

    /**
     * 以当前 App 用户身份创建上门维保订单。
     *
     * <p>联系人信息允许缺省，服务层将按实名、用户名和手机号顺序补齐。</p>
     *
     * @param distUserId 当前登录用户主键
     * @param dto 下单内容
     * @return 已创建订单的原始状态与金额
     */
    AppMaintenanceVO.OrderCreateVO createOrder(Long distUserId, MaintenanceOrderDTO dto);

    /**
     * 查询当前用户自己的维保订单。
     *
     * @param distUserId 当前登录用户主键
     * @return 按业务服务定义排序的订单列表
     */
    List<AppMaintenanceVO.OrderListItemVO> listOrders(Long distUserId);

    /**
     * 查询当前用户有权访问的维保订单详情及项目明细。
     *
     * @param distUserId 当前登录用户主键
     * @param orderId 维保订单主键
     * @return 订单及其服务项目
     */
    AppMaintenanceVO.OrderDetailVO getOrderDetail(Long distUserId, Long orderId);
}
