package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistServiceTechnician;
import com.ruoyi.backend.entity.domain.DistServiceTechnicianRatingLog;
import com.ruoyi.backend.entity.vo.DistServiceTechnicianRatingLogVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianRatingVO;
import com.ruoyi.backend.mapper.DistServiceTechnicianMapper;
import com.ruoyi.backend.mapper.DistServiceTechnicianRatingLogMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 服务技师评分的唯一写入入口。
 *
 * <p>评分值是为了派单排序和后台展示而保存的聚合快照，原始评价始终保存在各订单表中。
 * 所有自动评价累计与人工重设都锁定同一条技师记录，防止并发请求互相覆盖。</p>
 */
@Service
@RequiredArgsConstructor
public class ServiceTechnicianRatingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private final DistServiceTechnicianMapper technicianMapper;
    private final DistServiceTechnicianRatingLogMapper ratingLogMapper;

    /** 用户评价成功落单后累计评分；调用方必须与订单条件更新处于同一事务。 */
    public Integer recordReview(Long technicianId, Integer score) {
        if (technicianId == null) {
            return null;
        }
        if (score == null || score < 1 || score > 5) {
            throw new ServiceException("评价评分范围为 1 到 5");
        }
        DistServiceTechnician technician = requireLocked(technicianId);
        RatingAggregate aggregate = aggregateOf(technician);
        aggregate.total = aggregate.total.add(BigDecimal.valueOf(score));
        aggregate.weight++;
        applyAggregate(technician, aggregate, technician.getRatingBaselineTime());
        return currentEpoch(technician);
    }

    /**
     * 后台下架评价后撤销评分贡献。
     * 人工重设基准之前的原始评价已被基准分吸收，继续扣减会破坏管理员明确设定的当前评分，故只影响展示。
     */
    public void removeReview(Long technicianId, Integer score, Integer appliedEpoch) {
        if (technicianId == null || score == null || score < 1 || score > 5 || appliedEpoch == null) {
            return;
        }
        DistServiceTechnician technician = requireLocked(technicianId);
        // 评价写入聚合时保存代次。人工调整会创建新代次并吸收当时的存量权重，
        // 因此仅能撤销同代次内的评价，不能用秒级时间戳推断先后关系。
        if (appliedEpoch.intValue() != currentEpoch(technician)) {
            return;
        }
        RatingAggregate aggregate = aggregateOf(technician);
        if (aggregate.weight <= 0) {
            return;
        }
        aggregate.weight--;
        aggregate.total = aggregate.total.subtract(BigDecimal.valueOf(score));
        if (aggregate.weight == 0 || aggregate.total.compareTo(BigDecimal.ZERO) < 0) {
            aggregate.total = ZERO;
            aggregate.weight = 0;
        }
        applyAggregate(technician, aggregate, technician.getRatingBaselineTime());
    }

    /** 人工重设当前评分基准，并保留当前权重供后续用户评价继续累计。 */
    @Transactional(rollbackFor = Exception.class)
    public ServiceTechnicianRatingVO adjustRating(Long technicianId, BigDecimal requestedRating, String reason) {
        if (requestedRating == null || requestedRating.compareTo(BigDecimal.ZERO) < 0
            || requestedRating.compareTo(BigDecimal.valueOf(5)) > 0) {
            throw new ServiceException("评分范围为 0.0 到 5.0");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new ServiceException("调整原因不能为空");
        }
        // 评分服务也可能被定时任务或其他服务直接调用，不能只依赖控制器 DTO 的长度校验，
        // 否则超长原因会在数据库写入时失败，且无法向调用方返回明确的业务错误。
        if (normalizedReason.length() > 500) {
            throw new ServiceException("调整原因不能超过 500 个字符");
        }
        DistServiceTechnician technician = requireLocked(technicianId);
        RatingAggregate before = aggregateOf(technician);
        BigDecimal normalizedRating = requestedRating.setScale(1, RoundingMode.HALF_UP);
        RatingAggregate after = new RatingAggregate();
        if (normalizedRating.compareTo(BigDecimal.ZERO) == 0) {
            after.total = ZERO;
            after.weight = 0;
        } else {
            after.weight = Math.max(before.weight, 1);
            after.total = normalizedRating.multiply(BigDecimal.valueOf(after.weight)).setScale(2, RoundingMode.HALF_UP);
        }
        LocalDateTime baselineTime = LocalDateTime.now();
        // 每一次人工重设都是新的评分基准；后续订单评价会显式记录该代次。
        technician.setRatingEpoch(currentEpoch(technician) + 1);
        applyAggregate(technician, after, baselineTime);

        DistServiceTechnicianRatingLog log = new DistServiceTechnicianRatingLog();
        log.setTechnicianId(technicianId)
            .setAdjustmentType("RATING")
            .setBeforeRating(toRating(before)).setAfterRating(toRating(after))
            .setBeforeWeightCount(before.weight).setAfterWeightCount(after.weight)
            .setReason(normalizedReason).setOperatorId(SecurityUtils.getUserId())
            .setOperatorName(SecurityUtils.getUsername()).setCreateTime(baselineTime);
        ratingLogMapper.insert(log);
        return toRatingVO(after, baselineTime);
    }

    public IPage<DistServiceTechnicianRatingLogVO> listRatingLogs(Long technicianId, Integer pageNum, Integer pageSize) {
        if (technicianId == null || technicianMapper.selectById(technicianId) == null) {
            throw new ServiceException("技师不存在或已删除");
        }
        long normalizedPageNum = Math.max(pageNum == null ? 1 : pageNum, 1);
        long normalizedPageSize = Math.min(Math.max(pageSize == null ? 10 : pageSize, 1), 100);
        return ratingLogMapper.selectPage(new Page<DistServiceTechnicianRatingLog>(normalizedPageNum, normalizedPageSize),
                new LambdaQueryWrapper<DistServiceTechnicianRatingLog>()
                    .eq(DistServiceTechnicianRatingLog::getTechnicianId, technicianId)
                    .eq(DistServiceTechnicianRatingLog::getAdjustmentType, "RATING")
                    .orderByDesc(DistServiceTechnicianRatingLog::getId))
            .convert(this::toLogVO);
    }

    public DistServiceTechnicianRatingLogVO getLatestRatingLog(Long technicianId) {
        if (technicianId == null) {
            return null;
        }
        DistServiceTechnicianRatingLog log = ratingLogMapper.selectOne(
            new LambdaQueryWrapper<DistServiceTechnicianRatingLog>()
                .eq(DistServiceTechnicianRatingLog::getTechnicianId, technicianId)
                .eq(DistServiceTechnicianRatingLog::getAdjustmentType, "RATING")
                .orderByDesc(DistServiceTechnicianRatingLog::getId).last("LIMIT 1"));
        return log == null ? null : toLogVO(log);
    }

    private DistServiceTechnician requireLocked(Long technicianId) {
        DistServiceTechnician technician = technicianMapper.selectForRatingUpdate(technicianId);
        if (technician == null) {
            throw new ServiceException("技师不存在或已删除");
        }
        return technician;
    }

    private RatingAggregate aggregateOf(DistServiceTechnician technician) {
        RatingAggregate aggregate = new RatingAggregate();
        aggregate.weight = Math.max(technician.getRatingWeightCount() == null ? 0 : technician.getRatingWeightCount(), 0);
        BigDecimal total = technician.getRatingScoreTotal();
        // 发布评分字段前已有的档案没有聚合总分，按历史评分和既有权重平滑兼容。
        if (total == null) {
            BigDecimal rating = technician.getRating() == null ? BigDecimal.ZERO : technician.getRating();
            aggregate.total = rating.multiply(BigDecimal.valueOf(aggregate.weight)).setScale(2, RoundingMode.HALF_UP);
        } else {
            aggregate.total = total.setScale(2, RoundingMode.HALF_UP);
        }
        return aggregate;
    }

    private void applyAggregate(DistServiceTechnician technician, RatingAggregate aggregate, LocalDateTime baselineTime) {
        technician.setRatingScoreTotal(aggregate.total).setRatingWeightCount(aggregate.weight)
            .setRating(toRating(aggregate)).setRatingBaselineTime(baselineTime);
        if (technicianMapper.updateById(technician) != 1) {
            throw new ServiceException("更新技师评分失败，请稍后重试");
        }
    }

    private int currentEpoch(DistServiceTechnician technician) {
        return Math.max(technician.getRatingEpoch() == null ? 0 : technician.getRatingEpoch(), 0);
    }

    private BigDecimal toRating(RatingAggregate aggregate) {
        return aggregate.weight <= 0 ? ZERO
            : aggregate.total.divide(BigDecimal.valueOf(aggregate.weight), 2, RoundingMode.HALF_UP);
    }

    private ServiceTechnicianRatingVO toRatingVO(RatingAggregate aggregate, LocalDateTime baselineTime) {
        ServiceTechnicianRatingVO vo = new ServiceTechnicianRatingVO();
        vo.setRating(toRating(aggregate));
        vo.setReviewCount(aggregate.weight);
        vo.setRatingBaselineTime(baselineTime);
        return vo;
    }

    private DistServiceTechnicianRatingLogVO toLogVO(DistServiceTechnicianRatingLog log) {
        DistServiceTechnicianRatingLogVO vo = new DistServiceTechnicianRatingLogVO();
        BeanUtils.copyProperties(log, vo);
        return vo;
    }

    private static final class RatingAggregate {
        private BigDecimal total = ZERO;
        private int weight;
    }
}
