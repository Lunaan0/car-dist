package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarSalePackage;
import com.ruoyi.server.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.server.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.server.entity.vo.CarSalePackageVariantOptionVo;

import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 销售套餐数据访问。 */
public interface CarSalePackageMapper extends BaseMapper<CarSalePackage> {
    IPage<CarSalePackageAdminVo> selectAdminPage(Page<CarSalePackageAdminVo> page,
                                                  @Param("query") CarSalePackageAdminQueryDTO query);
    List<CarSalePackageVariantOptionVo> selectVariantOptions();
}
