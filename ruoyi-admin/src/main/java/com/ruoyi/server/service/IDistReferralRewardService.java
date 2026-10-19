package com.ruoyi.server.service;

import com.ruoyi.server.entity.vo.AppReferralIncomeVO;
import com.ruoyi.server.entity.vo.AppReferralManagerVO;
import com.ruoyi.server.entity.vo.AppManagerTeamOrderVO;
import com.ruoyi.server.entity.vo.AppManagerTeamMemberVO;
import com.ruoyi.server.entity.domain.DistReferralReward;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * App 车主转介绍收益与经理晋升信息服务。
 *
 * <p>查询结果基于当前用户的转介绍记录、收益汇总及组织关系聚合。该服务只用于当前登录用户自助查询，
 * 不能作为后台统计或跨用户查询入口。</p>
 *
 * @author author
 * @since 2026-07-03
 */
public interface IDistReferralRewardService extends IService<DistReferralReward> {

    /**
     * 查询车主转介绍收益概览和奖励规则。
     *
     * @param distUserId 当前登录 App 用户主键
     * @return 当前用户的收益汇总信息
     */
    AppReferralIncomeVO getIncomeInfo(Long distUserId);

    /** 查询车主V2贷款结清里程碑额度；月供抵扣已占用的推荐权益不再计入可用数量。 */
    LoanSettlementMilestoneProgress getLoanSettlementMilestoneProgress(Long distUserId);

    record LoanSettlementMilestoneProgress(int availableCount, int occupiedMonthlyOffsetCount) { }

    /**
     * 分页查询当前用户的推荐业务记录。
     *
     * <p>stage 只接受 pending、completed 或空值。关键词在被推荐人、车型、门店和订单号中匹配，
     * 过滤必须在数据库分页前完成，避免客户端只过滤当前页而漏掉其他页记录。</p>
     *
     * @param distUserId 当前登录 App 用户主键
     * @param pageNum 页码，从 1 开始
     * @param pageSize 每页条数，服务端最大允许 100
     * @param stage 业务阶段 pending/completed，空值表示全部
     * @param keyword 客户、车型、门店或订单号关键词
     * @return 当前用户有权查看的推荐记录分页
     */
    IPage<AppReferralIncomeVO.ReferralRecordVO> listReferralRecords(Long distUserId,
                                                                    Integer pageNum,
                                                                    Integer pageSize,
                                                                    String stage,
                                                                    String keyword);

    /**
     * 查询车主经理资格、团队规模和晋升进度。
     *
     * @param distUserId 当前登录 App 用户主键
     * @return 当前用户的经理运营信息
     */
    AppReferralManagerVO getManagerInfo(Long distUserId);

    /**
     * 分页查询当前营销主管全部下级成员的购车订单摘要。
     *
     * @param distUserId 当前登录 App 用户主键
     * @param pageNum 页码，从 1 开始
     * @param pageSize 每页条数，最大 100
     * @return 团队成员购车订单分页，不包含证件和贷款资料等敏感字段
     */
    IPage<AppManagerTeamOrderVO> listManagerTeamOrders(Long distUserId,
                                                        Integer pageNum,
                                                        Integer pageSize);

    /** 按平级截流规则分页查询当前有效营销主管可管理的成员。 */
    IPage<AppManagerTeamMemberVO> listManagerTeamMembers(Long distUserId,
                                                         Integer pageNum,
                                                         Integer pageSize,
                                                         String keyword,
                                                         String roleType,
                                                         String depthScope);
}
