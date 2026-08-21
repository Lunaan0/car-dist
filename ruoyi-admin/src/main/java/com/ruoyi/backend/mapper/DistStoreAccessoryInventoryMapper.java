package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistStoreAccessoryInventory;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 门店配件库存持久化访问。 */
public interface DistStoreAccessoryInventoryMapper extends BaseMapper<DistStoreAccessoryInventory> {

    /**
     * 首次使用某个门店配件组合时创建零库存行。唯一索引保证并发创建只会成功一次。
     */
    @Insert("INSERT IGNORE INTO dist_store_accessory_inventory "
        + "(store_id, accessory_id, stock, create_by, create_time, update_by, update_time, remark) "
        + "VALUES (#{storeId}, #{accessoryId}, 0, #{operatorName}, NOW(), #{operatorName}, NOW(), '')")
    int ensureInventoryRow(@Param("storeId") Long storeId, @Param("accessoryId") Long accessoryId,
                           @Param("operatorName") String operatorName);

    /** 获取库存行并加排他锁，库存调整和订单扣减必须在同一事务内调用。 */
    @Select("SELECT id, store_id, accessory_id, stock, create_by, create_time, update_by, update_time, remark "
        + "FROM dist_store_accessory_inventory WHERE store_id = #{storeId} AND accessory_id = #{accessoryId} FOR UPDATE")
    DistStoreAccessoryInventory selectForUpdate(@Param("storeId") Long storeId, @Param("accessoryId") Long accessoryId);

    @Update("UPDATE dist_store_accessory_inventory SET stock = #{stock}, update_by = #{operatorName}, update_time = NOW() "
        + "WHERE id = #{id}")
    int updateStock(@Param("id") Long id, @Param("stock") Integer stock, @Param("operatorName") String operatorName);

    @Select({"<script>",
        "SELECT a.id AS accessory_id, a.accessory_name, a.accessory_image, a.category_type, a.unit, a.status, a.price, ",
        "COALESCE(i.stock, 0) AS stock, i.update_by, i.update_time ",
        "FROM dist_accessory a LEFT JOIN dist_store_accessory_inventory i ",
        "ON i.accessory_id = a.id AND i.store_id = #{storeId} WHERE 1 = 1 ",
        "<if test='accessoryName != null and accessoryName != \"\"'> AND a.accessory_name LIKE CONCAT('%', #{accessoryName}, '%') </if>",
        "<if test='categoryType != null'> AND a.category_type = #{categoryType} </if>",
        "ORDER BY a.sort_order ASC, a.create_time DESC, a.id DESC",
        "</script>"})
    IPage<StoreAccessoryInventoryVO> selectInventoryPage(Page<StoreAccessoryInventoryVO> page,
                                                          @Param("storeId") Long storeId,
                                                          @Param("accessoryName") String accessoryName,
                                                          @Param("categoryType") Integer categoryType);
}
