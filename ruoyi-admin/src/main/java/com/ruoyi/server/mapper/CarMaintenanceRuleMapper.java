package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.CarMaintenanceRule;
import com.ruoyi.server.entity.vo.CarMaintenanceRuleVO;
import org.apache.ibatis.annotations.Param;

public interface CarMaintenanceRuleMapper extends BaseMapper<CarMaintenanceRule> {
    IPage<CarMaintenanceRuleVO> selectManagePage(Page<CarMaintenanceRuleVO> page,
                                                  @Param("keyword") String keyword,
                                                  @Param("enabled") Boolean enabled);
}
