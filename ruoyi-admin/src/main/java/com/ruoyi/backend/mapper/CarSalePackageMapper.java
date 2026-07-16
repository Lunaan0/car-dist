package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.CarSalePackage;
import com.ruoyi.backend.entity.dto.CarSalePackageAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CarSalePackageAdminVo;
import com.ruoyi.backend.entity.vo.CarSalePackageVariantOptionVo;

import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 销售套餐数据访问。 */
public interface CarSalePackageMapper extends BaseMapper<CarSalePackage> {
    IPage<CarSalePackageAdminVo> selectAdminPage(Page<CarSalePackageAdminVo> page,
                                                  @Param("query") CarSalePackageAdminQueryDTO query);
    List<CarSalePackageVariantOptionVo> selectVariantOptions();
}
