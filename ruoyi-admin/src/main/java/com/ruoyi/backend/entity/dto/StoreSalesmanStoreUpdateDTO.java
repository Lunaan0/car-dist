package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 后台调整业务员当前门店的请求参数。 */
@Data
public class StoreSalesmanStoreUpdateDTO {
    @NotNull(message = "目标门店ID不能为空")
    private Long storeId;

    @Size(max = 500, message = "调整原因不能超过500个字符")
    private String reason;
}
