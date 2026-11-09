package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.dto.DistRegistrationReviewQueryDTO;
import com.ruoyi.server.entity.vo.DistRegistrationReviewVO;

/**
 * 港澳台实名注册人工审核。
 */
public interface IDistRegistrationReviewService {

    IPage<DistRegistrationReviewVO> listPage(DistRegistrationReviewQueryDTO query);

    DistRegistrationReviewVO getDetail(Long id);

    void approve(Long id);

    void reject(Long id, String remark);
}
