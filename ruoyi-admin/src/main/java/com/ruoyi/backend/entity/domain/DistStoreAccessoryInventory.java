package com.ruoyi.backend.entity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 门店维度的配件库存。
 *
 * <p>该库存仅反映门店内部可用量，不参与商城下单资格校验；商城下单仍只以配件主表中的总部库存为准。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_store_accessory_inventory")
public class DistStoreAccessoryInventory extends BaseEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long storeId;

    private Long accessoryId;

    private Integer stock;
}
