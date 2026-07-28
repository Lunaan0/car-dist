package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** App 端发起支付时只声明业务单据与支付方式，金额由服务端读取业务快照。 */
@Data
public class PaymentCreateDTO {
    @NotBlank(message = "业务类型不能为空")
    private String bizType;
    @NotNull(message = "业务单据不能为空")
    private Long bizId;
    @NotBlank(message = "支付方式不能为空")
    private String paymentMethod;
}
