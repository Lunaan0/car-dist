package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.entity.domain.DistEquityGrant;
import com.ruoyi.server.entity.dto.DistEquityGrantPageDTO;
import com.ruoyi.server.entity.dto.DistEquityGrantSaveDTO;
import com.ruoyi.server.entity.dto.DistEquityGrantRevokeDTO;
import com.ruoyi.server.entity.dto.DistEquityTargetPageDTO;
import com.ruoyi.server.entity.vo.DistEquityGrantExportVO;
import com.ruoyi.server.entity.vo.DistEquitySummaryVO;
import com.ruoyi.server.entity.vo.DistEquityTargetVO;
import com.ruoyi.server.entity.vo.DistEquityGrantVO;

import java.util.List;

/**
 * 总部股权、期权及赠送份额发放服务。
 *
 * <p>所有管理操作均限定总部账号。发放记录固化受赠主体的组织快照，后续组织关系变更不影响历史权益台账；
 * 权益状态由生效日和解锁日推导，而非由前端传入。</p>
 */
public interface IDistEquityGrantService extends IService<DistEquityGrant> {

    /**
     * 按生效日期和解锁日期同步未作废记录的当前状态。
     * 作废记录是终态；只有数据库状态确实发生变化时才发送状态通知。
     */
    void syncCurrentGrantStatuses();

    /**
     * 分页查询发放记录，并同步当前自然日对应的权益状态。
     *
     * @param query 筛选与分页条件
     * @return 发放记录分页数据
     */
    IPage<DistEquityGrantVO> listPage(DistEquityGrantPageDTO query);

    /**
     * 查询完整发放记录集合，用于导出等非分页场景；筛选口径与分页查询一致。
     *
     * @param query 筛选条件
     * @return 发放记录列表
     */
    List<DistEquityGrant> listByQuery(DistEquityGrantPageDTO query);

    /** @param query 筛选条件 @return 已完成业务文案转换的导出行 */
    List<DistEquityGrantExportVO> listExportRows(DistEquityGrantPageDTO query);

    /**
     * 查询一条发放记录详情，并在返回前同步其权益状态。
     *
     * @param id 发放记录主键
     * @return 发放记录；不存在时抛出业务异常
     */
    DistEquityGrantVO getGrantInfo(Long id);

    /**
     * 汇总全网发放规模、受赠主体数和状态分布。
     *
     * @return 总部权益发放汇总数据
     */
    DistEquitySummaryVO getSummary();

    /**
     * 分页查询允许发放权益的门店与代理主体。
     *
     * @param query 搜索、层级与分页条件
     * @return 含组织与门店快照的候选对象分页数据
     */
    IPage<DistEquityTargetVO> listTargetPage(DistEquityTargetPageDTO query);

    /**
     * 向多个符合层级要求的合作主体批量发放权益。
     *
     * <p>整个批次在一个事务内完成，任意对象无效或保存失败都会回滚全部记录。</p>
     *
     * @param dto 发放额度、日期、锁定期及目标对象
     */
    void addGrant(DistEquityGrantSaveDTO dto);

    /**
     * 修改单条发放记录的额度与时间条件，不改变原始受赠主体快照。
     *
     * @param dto 含记录主键的修改内容
     */
    void editGrant(DistEquityGrantSaveDTO dto);

    /** 作废记录但不删除原始授予台账，保证资本权益可审计。 */
    void revokeGrant(DistEquityGrantRevokeDTO dto);
}
