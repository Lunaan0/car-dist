package com.ruoyi.backend.service;

import com.ruoyi.backend.entity.dto.CalculatePriceDto;
import com.ruoyi.backend.entity.vo.CalculatePriceVo;

/**
 * 购车金融方案算价服务。
 *
 * <p>本服务中的所有金额均以分为单位，避免在领域层使用浮点数表示金额而产生精度偏差。
 * 返回对象只提供算价所需的原始金额和比例；货币格式化、展示文案等表现层处理由调用方负责。</p>
 *
 * @author Liuwl
 * @since 2026/6/30
 */
public interface PriceCalculateService {
    /**
     * 按贷款方案计算首付、月供及利息。
     *
     * <p>当首付比例和贷款年限均未选择时，返回仅包含车辆基础价格的结果，
     * 不生成贷款金额。该约定用于支持前端在用户选择金融方案前预览车型价格。</p>
     *
     * @param priceDto 车型配置及贷款参数
     * @return 以分为单位的原始算价结果
     */
    CalculatePriceVo calculate(CalculatePriceDto priceDto);

    /**
     * 按全款方案计算车辆价格。
     *
     * <p>全款方案不产生贷款本金、月供或利息，首付金额等于车辆价格。</p>
     *
     * @param variantId 车型配置主键
     * @return 以分为单位的原始算价结果
     */
    CalculatePriceVo calculateFullPayment(Long variantId);

    /** 按全款方式计算，套餐金额与裸车价格一并纳入订单金额。 */
    CalculatePriceVo calculateFullPayment(Long variantId, Long packageId);

    /**
     * 根据当前默认金融规则预估最低月供。
     *
     * <p>该方法固定使用 40% 首付、4 年贷款期限，仅用于车型列表等无用户自选金融参数的预览场景，
     * 不能替代实际下单时的 {@link #calculate(CalculatePriceDto)} 结果。</p>
     *
     * @param totalPrice 车辆价格，单位为分
     * @return 预估月供，单位为分
     */
    Long getMinMonthlyPaymentCents(Long totalPrice);
}
