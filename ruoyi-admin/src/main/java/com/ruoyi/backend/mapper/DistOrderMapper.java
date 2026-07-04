package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import com.ruoyi.backend.entity.vo.OrderManagePageVo;
import org.apache.ibatis.annotations.Param;

public interface DistOrderMapper extends BaseMapper<CarOrder> {

    IPage<OrderManagePageVo> selectPageWithCustomer(Page<OrderManagePageVo> page, @Param("dto") OrderPageDTO dto);
}
