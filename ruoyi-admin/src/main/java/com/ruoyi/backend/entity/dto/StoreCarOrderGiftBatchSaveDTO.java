package com.ruoyi.backend.entity.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 门店同步订单待发放礼品清单参数。 */
@Data
public class StoreCarOrderGiftBatchSaveDTO {
    @NotNull(message = "礼品清单不能为空")
    @Size(max = 100, message = "一次最多设置100项礼品")
    private List<@Valid Item> items;

    @Data
    public static class Item {
        @NotNull(message = "礼品不能为空")
        private Long giftId;

        @NotNull(message = "礼品数量不能为空")
        private Integer quantity;
    }
}
