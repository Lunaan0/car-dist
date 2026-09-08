package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.DeliveryRuleConfigDTO;
import com.ruoyi.backend.entity.vo.DeliveryOwnerPreviewVO;
import com.ruoyi.backend.entity.vo.OwnerReferralRewardRuleVO;

/**
 * 交付服务费归属与全网分佣规则配置服务。
 *
 * <p>配置最终持久化在系统参数表中。读取时需要兼容历史键值，写入时同步维护新旧键，
 * 因而调用方应统一通过本接口访问，不能直接读取或写入配置键。</p>
 */
public interface IDeliveryRuleConfigService {

    /**
     * 读取完整规则并为缺失或无效的历史配置补齐默认值。
     *
     * @return 可直接用于后台编辑和业务判定的完整配置
     */
    DeliveryRuleConfigDTO getConfig();

    /**
     * 读取车主转介绍奖励对外生效金额。
     *
     * <p>管理端保存的金额只有在“启用车主转介绍奖励”打开时才参与前端展示；
     * 关闭时统一回落到当前 App 端既有默认金额，避免未启用配置时把后台草稿值暴露给业务页面。</p>
     *
     * @return 可直接返回给前端或供 App 聚合接口复用的有效金额
     */
    OwnerReferralRewardRuleVO getEffectiveOwnerReferralRewardRule();

    /**
     * 校验并持久化完整规则集，同时更新兼容旧业务逻辑的历史配置键。
     *
     * @param dto 完整的交付与分佣配置；新车、保险、配件、充电、售后五类业务分佣规则必须齐全
     */
    void saveConfig(DeliveryRuleConfigDTO dto);

    /**
     * 根据当前有效配置预览一笔订单的交付服务费最终归属。
     *
     * <p>该结果仅解释当前配置下的归属规则，不替代订单结算时落库的实际分佣快照。</p>
     *
     * @param orderUserId 订单下单人主键，可为空
     * @param storeId 提车门店主键，可为空
     * @return 归属类型、归属对象和规则说明
     */
    DeliveryOwnerPreviewVO resolveDeliveryOwnerPreview(Long orderUserId, Long storeId);
}
