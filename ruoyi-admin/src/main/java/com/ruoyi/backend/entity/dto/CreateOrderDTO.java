package com.ruoyi.backend.entity.dto;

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

    /** 贷款订单必填；全款订单必须为空或为 0，具体组合规则由订单服务统一校验。 */
    private Integer downPaymentRatio;

    /** 贷款订单必填；全款订单必须为空或为 0，避免 DTO 层的无条件校验误伤全款流程。 */
    private Integer loanYears;
    private String paymentType;

    private Long storeId;

    private String vehicleColor;

    /** 保险选项由后端报价，并与报价金额一同冻结到订单快照。 */
    private String thirdPartyCoverage;
    private String seatCoverage;
    private List<String> additionalCoverages;
}
