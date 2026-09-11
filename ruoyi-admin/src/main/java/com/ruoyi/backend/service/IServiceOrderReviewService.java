package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewCreateDTO;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;
import com.ruoyi.backend.entity.vo.ServiceOrderReviewVO;

/**
 * 服务订单评价统一业务接口。
 *
 * <p>维保、救援和充电评价都附着在原订单上，不单独维护评价实体。该接口统一管理车主侧的评价提交、
 * 查询，以及后台侧的评价复盘和下架，确保评价状态与技师评分贡献在同一业务边界内维护。</p>
 */
public interface IServiceOrderReviewService {

    String ORDER_TYPE_MAINTENANCE = "MAINTENANCE";
    String ORDER_TYPE_RESCUE = "RESCUE";
    String ORDER_TYPE_CHARGING = "CHARGING";

    /**
     * 提交当前用户的服务订单评价。
     *
     * @param orderType 订单类型
     * @param userId 当前 App 用户主键
     * @param orderId 订单主键
     * @param dto 评价分数和原始评价内容
     * @return 已保存的评价原始数据
     */
    ServiceOrderReviewVO create(String orderType, Long userId, Long orderId, ServiceOrderReviewCreateDTO dto);

    /**
     * 查询当前用户可见的服务订单评价。
     *
     * @param orderType 订单类型
     * @param userId 当前 App 用户主键
     * @param orderId 订单主键
     * @return 评价原始数据；尚未评价或评价已下架时返回 {@code null}
     */
    ServiceOrderReviewVO get(String orderType, Long userId, Long orderId);

    /** 查询后台评价复盘分页。 */
    IPage<DistServiceOrderReviewPageVO> listManagePage(ServiceOrderReviewPageDTO query);

    /** 查询后台评价详情，并校验当前后台用户的数据权限。 */
    DistServiceOrderReviewPageVO getManageDetail(Long id);

    /**
     * 仅从后台评价中心下架评价，不改变 App 侧评价可见性或技师评分贡献。
     *
     * <p>下架只修改后台专用评价隐藏标记，订单和评价原始内容继续保留用于审计。</p>
     */
    void markReviewDeleted(String orderType, Long orderId);
}
