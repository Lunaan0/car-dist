package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewDetailVO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;

/** 后台服务订单评论只读管理服务。 */
public interface IDistServiceOrderReviewService {

    IPage<DistServiceOrderReviewPageVO> listManagePage(ServiceOrderReviewPageDTO query);

    DistServiceOrderReviewDetailVO getManageDetail(Long id);
}
