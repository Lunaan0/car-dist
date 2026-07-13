package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * App 合同签署记录服务。
 *
 * <p>所有查询和签署动作均按当前 App 用户隔离。签署确认会同步相关业务摘要，
 * 因而调用方只能通过本接口更新合同状态，不能直接修改合同记录。</p>
 *
 * @author author
 * @since 2026-07-04
 */
public interface IDistContractSignRecordService extends IService<DistContractSignRecord> {

    /** @param distUserId 当前登录 App 用户主键 @return 待签、已签统计及合同卡片 */
    AppContractSignCenterVO getSignCenter(Long distUserId);

    /** @param distUserId 当前登录 App 用户主键 @param recordId 合同记录主键 @return 用户本人可访问的合同详情 */
    AppContractDetailVO getContractDetail(Long distUserId, Long recordId);

    /**
     * 记录首次查看时间，重复打开不覆盖原始时刻。
     *
     * @param distUserId 当前登录 App 用户主键
     * @param recordId 合同记录主键
     * @return 更新后的合同详情
     */
    AppContractDetailVO markViewed(Long distUserId, Long recordId);

    /**
     * 确认签署合同并同步经理、门店或订单等关联业务摘要。
     *
     * @param distUserId 当前登录 App 用户主键
     * @param recordId 合同记录主键
     * @return 签署后的合同详情
     */
    AppContractDetailVO confirmSigned(Long distUserId, Long recordId);
}
