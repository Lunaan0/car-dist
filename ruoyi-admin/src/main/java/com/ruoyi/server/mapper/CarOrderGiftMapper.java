package com.ruoyi.server.mapper;

import com.ruoyi.server.support.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarOrderGift;
import com.ruoyi.server.entity.dto.CarOrderGiftQueryDTO;
import com.ruoyi.server.entity.vo.CarOrderGiftManageVO;
import com.ruoyi.server.entity.vo.CarOrderGiftOrderOptionVO;
import com.ruoyi.server.entity.vo.CarOrderGiftPublicVO;
import com.ruoyi.server.support.DepartmentTaskScopePolicy;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 订单礼品记录持久化访问。 */
public interface CarOrderGiftMapper extends BaseMapper<CarOrderGift> {

    CarOrderGift selectByIdForUpdate(@Param("id") Long id);

    CarOrderGift selectByOrderAndGiftForUpdate(@Param("orderId") Long orderId,
                                               @Param("giftId") Long giftId);

    @org.apache.ibatis.annotations.Select("SELECT * FROM car_order_gift WHERE order_id = #{orderId} FOR UPDATE")
    List<CarOrderGift> selectByOrderForUpdate(@Param("orderId") Long orderId);

    IPage<CarOrderGiftManageVO> selectManagePage(Page<CarOrderGiftManageVO> page,
                                                 @Param("dto") CarOrderGiftQueryDTO queryDTO,
                                                 @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);

    List<CarOrderGiftPublicVO> selectPublicByOrderId(@Param("orderId") Long orderId);

    List<CarOrderGiftOrderOptionVO> selectOrderOptions(@Param("keyword") String keyword,
                                                       @Param("limit") Integer limit,
                                                       @Param("departmentScope") DepartmentTaskScopePolicy.Scope departmentScope);
}
