package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.vo.AppContractDetailVO;
import com.ruoyi.backend.entity.vo.AppContractSignCenterVO;
import com.ruoyi.backend.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.backend.entity.domain.DistContractSignRecord;
import com.ruoyi.backend.entity.dto.ElectronicContractCallbackDTO;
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

    /** 车主支付定金后创建或复用该订单的综合购车合同。 */
    AppContractDetailVO preparePurchaseContract(Long distUserId, Long orderId);

    /**
     * 定金退款后的合同补偿：待签合同可取消；已签合同保留法律证据并标记待终止。
     */
    void compensatePurchaseContractRefund(Long distUserId, Long orderId);

    /** 推荐三位不同车主达标后，生成与所属门店/公司签署的营销主管劳务合同。 */
    AppContractDetailVO prepareMarketingManagerContract(Long distUserId);

    /** 资格订单在签约前退款时撤销尚未生效的营销主管劳务合同。 */
    void cancelPendingMarketingManagerContract(Long distUserId);

    /** 为门店负责人生成双方签署的门店合作合同。 */
    AppContractDetailVO prepareStoreCooperationContract(Long distUserId, Long storeId);

    /** 达到有效门店门槛后为省级代理生成区域授权合同。 */
    AppContractDetailVO prepareAreaAuthorizationContract(Long distUserId);

    /** 为已绑定分公司主体的市代或区代生成分公司经营协议。 */
    AppContractDetailVO prepareRegionOperationContract(Long distUserId);

    /** 创建或复用正式电子签流程并返回短时效 App H5 签署地址；该入口不会隐式执行模拟签署。 */
    ElectronicContractLaunchVO startSigning(Long distUserId, Long recordId);

    /**
     * 本地联调签署入口。仅在两个模拟安全开关均开启时用于代理经营协议，
     * 复用代理开通业务回写，不调用腾讯电子签，也不允许模拟其他合同类型。
     */
    ElectronicContractLaunchVO simulateSigning(Long distUserId, Long recordId);

    /** 应用已完成验签的供应商回调；全部参与方签署且归档后合同才生效。 */
    void applyProviderCallback(ElectronicContractCallbackDTO callback);
}
