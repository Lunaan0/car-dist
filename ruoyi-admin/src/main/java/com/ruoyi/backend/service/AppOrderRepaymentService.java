package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppOrderRepaymentDetailVO;

public interface AppOrderRepaymentService {

    AppOrderRepaymentDetailVO getRepaymentDetail(Long distUserId, Long orderId);
}
