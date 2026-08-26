package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class CreateOrderDTO
{
    /**
     * 车主端一次点击生成，并在失败重试期间保持不变。服务端与车主联合唯一，
     * 防止弱网、双击和网关重试生成重复订单。
     */
    @NotBlank(message = "下单幂等键不能为空")
    @Size(max = 64, message = "下单幂等键长度不能超过64")
    private String clientRequestId;

    @NotNull(message = "请选择车型配置")
    private Long variantId;

    /** 所选销售套餐；为空时按裸车版本下单。 */
    private Long packageId;

    /** 贷款订单必填且允许为 0 表示零首付；全款订单必须为空或为 0，具体组合规则由订单服务统一校验。 */
    @Min(value = 0, message = "贷款订单首付比例不能小于0")
    @Max(value = 99, message = "贷款订单首付比例必须小于100")
    private Integer downPaymentRatio;

    /** 贷款订单必填且最多7年；全款订单必须为空或为0，组合完整性仍由订单服务统一校验。 */
    @Min(value = 0, message = "贷款年限不能小于0")
    @Max(value = 7, message = "贷款年限不能超过7年")
    private Integer loanYears;
    private String paymentType;

    /** paymentType=free_car 时必填，必须是当前用户已在所选门店完成核销的资格。 */
    private Long freeCarRedemptionId;

    private Long storeId;

    private String vehicleColor;

    /**
     * App 下单时选择的保险产品。允许为空以兼容保险产品尚未维护完成时的既有下单流程；
     * 非空时由服务端再次校验为启用产品，并将完整产品配置固化到订单保险快照。
     */
    private Long insuranceProductId;

    /**
     * 用户确认的保险保障项 ID。服务端会强制补齐产品中的基本险，且拒绝提交不属于所选产品的项目；
     * 因而客户端只能决定非基本险是否加入订单，不能取消后台配置的基本险。
     */
    private List<Long> insuranceCoverageItemIds;

    /** 保险选项由后端报价，并与报价金额一同冻结到订单快照。 */
    private String thirdPartyCoverage;
    private String seatCoverage;
    private List<String> additionalCoverages;
}
