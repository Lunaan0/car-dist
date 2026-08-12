package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;
import com.ruoyi.backend.entity.vo.AppRepaymentOverviewVO;
import com.ruoyi.backend.entity.vo.AppOrderFlowVO;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 购车订单应用服务。
 *
 * <p>除继承的订单持久化能力外，该接口承载 App 端贷款订单的还款信息聚合。
 * 服务层仅返回可计算的原始状态、金额和日期；展示金额、状态文本等字段为现有 App 协议的兼容字段，
 * 新增调用方应优先基于原始字段进行展示转换。</p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface ICarOrderService extends IService<CarOrder> {

    /**
     * 查询当前 App 用户有权访问的指定订单流程。
     */
    AppOrderFlowVO getAppOrderFlow(Long distUserId, Long orderId);

    /**
     * 查询当前 App 用户有权访问的贷款订单还款明细。
     *
     * <p>允许订单下单人或实际购车人访问；非贷款订单、缺少贷款快照或无访问权限时抛出业务异常。</p>
     *
     * @param distUserId 当前登录的分销用户主键
     * @param orderId 购车订单主键
     * @return 贷款本金、期数、进度和最近还款记录
     */
    AppOrderRepaymentDetailVO getRepaymentDetail(Long distUserId, Long orderId);

    /**
     * 为业务员客户生命周期页复用贷款还款聚合逻辑。
     *
     * <p>生命周期服务已经完成业务员与客户归属校验，这里只校验订单属于指定车主，
     * 避免把业务员身份误传为车主身份导致权限判断错误。</p>
     */
    AppOrderRepaymentDetailVO getRepaymentDetailForCustomer(Long customerUserId, Long orderId);

    /**
     * 查询当前 App 用户最后一笔已完成贷款购车订单的还款明细。
     *
     * <p>月供抵扣页默认入口不应拿“最近任意订单”查询，否则全款订单或未补齐贷款快照的订单会误报。
     * 这里在服务端筛选贷款订单，并跳过缺少贷款快照的历史异常数据。</p>
     *
     * @param distUserId 当前登录的分销用户主键
     * @return 最后一笔已完成贷款购车订单的还款明细
     */
    AppOrderRepaymentDetailVO getCurrentRepaymentDetail(Long distUserId);

    /** 返回全部有效贷款，并以最近到期的一笔作为默认展示。 */
    AppRepaymentOverviewVO getRepaymentOverview(Long distUserId);
}
