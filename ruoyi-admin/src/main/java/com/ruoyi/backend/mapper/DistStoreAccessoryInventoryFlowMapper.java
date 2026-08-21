package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistStoreAccessoryInventoryFlow;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryFlowVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 门店配件库存流水持久化访问。 */
public interface DistStoreAccessoryInventoryFlowMapper extends BaseMapper<DistStoreAccessoryInventoryFlow> {

    @Select({"<script>",
        "SELECT f.id, f.store_id, s.store_name, f.accessory_id, f.accessory_name, f.flow_type, f.change_quantity, ",
        "f.before_stock, f.after_stock, f.reason, f.operator_name, f.order_id, f.order_item_id, f.create_time ",
        "FROM dist_store_accessory_inventory_flow f ",
        "LEFT JOIN dist_store s ON s.id = f.store_id ",
        "WHERE f.store_id = #{storeId} ",
        "<if test='accessoryId != null'> AND f.accessory_id = #{accessoryId} </if>",
        "<if test='flowType != null and flowType != \"\"'> AND f.flow_type = #{flowType} </if>",
        "ORDER BY f.id DESC",
        "</script>"})
    IPage<StoreAccessoryInventoryFlowVO> selectFlowPage(Page<StoreAccessoryInventoryFlowVO> page,
                                                         @Param("storeId") Long storeId,
                                                         @Param("accessoryId") Long accessoryId,
                                                         @Param("flowType") String flowType);
}
