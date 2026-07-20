package com.ruoyi.backend.entity.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 门店端为未归属配件订单指定负责业务员的请求参数。 */
@Data
public class StoreAccessoryOrderAssignDTO {

    /** 目标业务员必须是当前门店内启用的 SALESMAN 账号。 */
    @NotNull(message = "业务员不能为空")
    private Long salesmanId;
}
