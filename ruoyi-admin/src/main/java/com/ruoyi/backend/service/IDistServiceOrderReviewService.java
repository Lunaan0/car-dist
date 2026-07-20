package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewDetailVO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;

/** 后台服务订单评论只读管理服务。 */
public interface IDistServiceOrderReviewService {

    IPage<DistServiceOrderReviewPageVO> listManagePage(ServiceOrderReviewPageDTO query);

    DistServiceOrderReviewDetailVO getManageDetail(Long id);

    /**
     * 逻辑删除评论所属订单。评论嵌入订单表，订单被逻辑删除后评论自然不再出现在评论中心。
     */
    void markReviewDeleted(String orderType, Long orderId);
}
