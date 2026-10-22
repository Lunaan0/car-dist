package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.server.entity.domain.CarGift;
import com.ruoyi.server.entity.vo.CarGiftOptionVO;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 礼品库持久化访问。 */
public interface CarGiftMapper extends BaseMapper<CarGift> {

    /** 锁定礼品行，使停用、删除与订单礼品新增串行化。 */
    @Select("SELECT * FROM car_gift WHERE id = #{id} FOR UPDATE")
    CarGift selectByIdForUpdate(@Param("id") Long id);

    @org.apache.ibatis.annotations.Select("<script>SELECT id, gift_name, category_name, image_object_key, specification, unit, reference_price_cents FROM car_gift WHERE status = 'enabled' <if test='keyword != null and keyword != \"\"'>AND (gift_name LIKE CONCAT('%', #{keyword}, '%') OR category_name LIKE CONCAT('%', #{keyword}, '%') OR specification LIKE CONCAT('%', #{keyword}, '%'))</if> ORDER BY sort_order ASC, gift_name ASC, id ASC LIMIT #{offset}, #{limit}</script>")
    List<CarGiftOptionVO> selectStoreOptions(@Param("keyword") String keyword,
                                              @Param("offset") Integer offset,
                                              @Param("limit") Integer limit);
}
