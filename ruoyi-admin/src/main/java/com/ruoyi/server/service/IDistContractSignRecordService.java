package com.ruoyi.server.service;

import com.ruoyi.server.entity.vo.AppContractDetailVO;
import com.ruoyi.server.entity.vo.AppContractSignCenterVO;
import com.ruoyi.server.entity.vo.ElectronicContractLaunchVO;
import com.ruoyi.server.entity.vo.RegionPromotionContractRebuildVO;
import com.ruoyi.server.entity.vo.QizongHistoryPreviewVO;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.dto.ElectronicContractCallbackDTO;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.enums.ContractType;
import com.ruoyi.server.enums.ContractBizType;
import java.util.List;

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

    /** 兼容旧客户端的停用接口；不得通过 App 手工将合同置为已签。 */
    AppContractDetailVO confirmSigned(Long distUserId, Long recordId);

    /** 车主支付定金后（免费车为已绑定有效兑换资格）创建或复用该订单的购车合同。 */
    AppContractDetailVO preparePurchaseContract(Long distUserId, Long orderId);

    /** 关联购车合同已签后，为购车人创建或复用分销商授权及转介绍奖励合同。 */
    AppContractDetailVO prepareDistributorAuthorizationContract(Long distUserId, Long orderId);

    /**
     * 定金退款后的合同补偿：待签合同可取消；已签合同保留法律证据并标记待终止。
     */
    void compensatePurchaseContractRefund(Long distUserId, Long orderId);

    /** 推荐三位不同车主达标、选店并通过审核后，生成与所选门店分公司签署的门店合作协议。 */
    AppContractDetailVO prepareMarketingManagerContract(Long distUserId);

    /** 资格订单在签约前退款时撤销尚未生效的门店合作协议，并回退晋升申请。 */
    void cancelPendingMarketingManagerContract(Long distUserId);

    /** 为门店负责人生成双方签署的门店合作合同。 */
    AppContractDetailVO prepareStoreCooperationContract(Long distUserId, Long storeId);

    /**
     * 总部审核线下签约证明后使门店合作合同生效。
     *
     * <p>该入口仅用于已上传证明的历史/线下签约场景，必须复用合同生效后的门店摘要同步和签约事件，
     * 不能由调用方直接修改门店合同状态。</p>
     */
    void approveOfflineStoreContractProof(Long storeId, String proofUrls);

    /** 达到有效门店门槛后为省级代理生成区域授权合同。 */
    AppContractDetailVO prepareAreaAuthorizationContract(Long distUserId);

    /** 为已绑定分公司主体的市代或区代生成分公司经营协议。 */
    AppContractDetailVO prepareRegionOperationContract(Long distUserId);

    /** 原申请门店为已审核通过的区域资格申请生成或复用对应经营协议。 */
    AppContractDetailVO prepareRegionPromotionContract(Long storeUserId, Long applicationId);

    /** 原申请门店进入本申请的经营协议签署页。 */
    ElectronicContractLaunchVO startRegionPromotionSigning(Long storeUserId, Long applicationId);

    /** 原申请门店刷新本申请经营协议的签署会话。 */
    ElectronicContractLaunchVO getRegionPromotionSigningSession(Long storeUserId, Long applicationId);

    /** 后台撤销无已签参与方的异常企宗流程，并基于当前有效配置重建区域经营协议。 */
    RegionPromotionContractRebuildVO rebuildRegionPromotionContract(Long recordId, Long operatorId, String reason);

    /** 创建或复用正式电子签流程并返回 App 跳企宗微信小程序的动态路径；该入口不会隐式执行模拟签署。 */
    ElectronicContractLaunchVO startSigning(Long distUserId, Long recordId);

    /** 查询已冻结合同的签署会话状态；只读，不生成新的企宗小程序跳转路径。 */
    ElectronicContractLaunchVO getSigningSession(Long distUserId, Long recordId);

    /** 当前订单车主或合同参与方按需获取短时只读预览地址。 */
    String createReadOnlyPreviewUrl(Long distUserId, Long recordId);

    /**
     * 本地联调签署入口。仅在两个模拟安全开关均开启时用于代理经营协议，
     * 复用代理开通业务回写，不调用企宗电子签，也不允许模拟其他合同类型。
     */
    ElectronicContractLaunchVO simulateSigning(Long distUserId, Long recordId);

    /** 应用已完成验签的供应商回调；全部参与方签署且归档后合同才生效。 */
    void applyProviderCallback(ElectronicContractCallbackDTO callback);

    /**
     * 在异步入队前校验企宗回调与冻结合同的流程、主体和 customerData 关联，返回合同记录编号。
     * 该方法只读，不推进合同状态。
     */
    Long validateProviderCallback(ElectronicContractCallbackDTO callback);

    /** 后台按已知 FlowId 查询企宗现状，返回确认导入前的脱敏摘要。 */
    QizongHistoryPreviewVO previewPurchaseContractHistory(String flowId, String orderNo);

    QizongHistoryPreviewVO previewContractHistory(String flowId, ContractType contractType, Long companyId);

    /** 后台将企宗历史流程幂等关联到指定购车订单。 */
    Long importPurchaseContractHistory(String flowId, String orderNo, Long operatorSysUserId);

    Long importContractHistory(String flowId, ContractType contractType, Long companyId, Long operatorSysUserId);

    /** 后台在历史流程登记后补充业务对象关联；已签合同仅在关联完整后生效。 */
    Long completeHistoryBusinessAssociation(Long recordId, ContractBizType bizType, Long bizId,
            Long operatorSysUserId);

    /** 后台按本地流程号主动查询企宗状态并合并参与方进度。 */
    void refreshQizongSignatureProgress(Long recordId);
}
