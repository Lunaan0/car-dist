package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistOwnerSalesmanAttribution;
import com.ruoyi.server.entity.vo.OwnerSalesmanAttributionVO;
import com.ruoyi.server.entity.vo.OwnerSalesmanOptionVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface DistOwnerSalesmanAttributionMapper extends BaseMapper<DistOwnerSalesmanAttribution> {

    IPage<OwnerSalesmanAttributionVO> selectManagePage(
        Page<OwnerSalesmanAttributionVO> page,
        @Param("ownerKeyword") String ownerKeyword,
        @Param("salesmanKeyword") String salesmanKeyword,
        @Param("storeId") Long storeId,
        @Param("sourceType") String sourceType,
        @Param("permanent") Boolean permanent,
        @Param("attributed") Boolean attributed);

    List<OwnerSalesmanOptionVO> selectActiveSalesmanOptions(@Param("keyword") String keyword);
}
