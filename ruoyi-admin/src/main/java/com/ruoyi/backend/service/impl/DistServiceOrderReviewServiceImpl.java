package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.dto.ServiceOrderReviewPageDTO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewDetailVO;
import com.ruoyi.backend.entity.vo.DistServiceOrderReviewPageVO;
import com.ruoyi.backend.mapper.DistServiceOrderReviewMapper;
import com.ruoyi.backend.service.IDistServiceOrderReviewService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 后台评论查询服务。
 *
 * <p>运营后台只可查询用户原始评价，禁止通过此服务修改、删除评价，确保订单复盘记录可追溯。</p>
 */
@Service
@RequiredArgsConstructor
public class DistServiceOrderReviewServiceImpl
    implements IDistServiceOrderReviewService {

    private final DistServiceOrderReviewMapper reviewMapper;

    @Override
    public IPage<DistServiceOrderReviewPageVO> listManagePage(ServiceOrderReviewPageDTO query) {
        ServiceOrderReviewPageDTO effectiveQuery = query == null ? new ServiceOrderReviewPageDTO() : query;
        long pageNum = effectiveQuery.getPageNum() == null || effectiveQuery.getPageNum() < 1
            ? 1 : effectiveQuery.getPageNum();
        long pageSize = effectiveQuery.getPageSize() == null || effectiveQuery.getPageSize() < 1
            ? 10 : Math.min(effectiveQuery.getPageSize(), 100);

        return reviewMapper.selectManagePage(
            new Page<>(pageNum, pageSize),
            normalize(effectiveQuery.getOrderType()),
            normalize(effectiveQuery.getOrderNo()),
            effectiveQuery.getScore(),
            normalize(effectiveQuery.getKeyword())
        );
    }

    @Override
    public DistServiceOrderReviewDetailVO getManageDetail(Long id) {
        if (id == null || id == 0) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        DistServiceOrderReviewDetailVO detail = reviewMapper.selectManageDetail(id);
        if (detail == null) {
            throw new ServiceException("订单评论不存在或已删除");
        }
        return detail;
    }

    private String normalize(String value) {
        if (StringUtils.isEmpty(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
