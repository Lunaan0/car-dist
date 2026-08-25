package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 门店从历史已核验记录继续登记免费车交付。
 *
 * <p>该流程已经完成过门店动态码核验，因此只接收交付阶段需要补齐的
 * VIN 和交付凭证，不再次接收或依赖短时有效的动态码。</p>
 */
@Data
public class AppFreeCarResumeDeliverDTO {
    @NotBlank(message = "VIN不能为空")
    @Pattern(regexp = "^[A-HJ-NPR-Za-hj-npr-z0-9]{17}$", message = "VIN格式不正确")
    private String vin;

    @NotBlank(message = "交付凭证不能为空")
    private String deliveryProofObjectKey;
}
