package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistOrder;
import com.ruoyi.backend.entity.dto.OrderPageDTO;
import org.apache.ibatis.annotations.Param;

public interface DistOrderMapper extends BaseMapper<DistOrder> {

    IPage<DistOrder> selectPageWithCustomer(Page<DistOrder> page, @Param("dto") OrderPageDTO dto);
}