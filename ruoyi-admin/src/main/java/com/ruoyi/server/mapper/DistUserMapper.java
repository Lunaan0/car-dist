package com.ruoyi.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.server.entity.domain.DistUser;
import com.ruoyi.server.entity.vo.DistUserManageVO;
import com.ruoyi.server.entity.vo.OwnerUserManageVO;
import com.ruoyi.server.entity.vo.MarketingManagerAdminVO;
import com.ruoyi.server.entity.vo.DistUserTreeChildCountVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DistUserMapper extends BaseMapper<DistUser> {

    IPage<DistUserManageVO> selectManagePage(Page<DistUserManageVO> page,
                                             @Param("keyword") String keyword,
                                             @Param("phone") String phone,
                                             @Param("roleType") String roleType,
                                             @Param("level") Integer level,
                                             @Param("status") Boolean status,
                                             @Param("jobStatus") String jobStatus,
                                             @Param("parentId") Long parentId,
                                             @Param("storeId") Long storeId,
                                             @Param("provinceName") String provinceName,
                                             @Param("cityName") String cityName,
                                             @Param("districtName") String districtName,
                                             @Param("userIds") List<Long> userIds);

    DistUserManageVO selectManageDetail(@Param("id") Long id);

    DistUser selectManageUser(@Param("id") Long id);

    List<DistUserTreeChildCountVO> selectTreeChildCounts(@Param("parentIds") List<Long> parentIds,
                                                         @Param("userIds") List<Long> userIds);

    IPage<OwnerUserManageVO> selectOwnerManagePage(Page<OwnerUserManageVO> page,
        @Param("keyword") String keyword, @Param("phone") String phone, @Param("status") Boolean status,
        @Param("provinceName") String provinceName, @Param("cityName") String cityName,
        @Param("districtName") String districtName);

    OwnerUserManageVO selectOwnerManageDetail(@Param("id") Long id);

    IPage<MarketingManagerAdminVO> selectMarketingManagerApplicationPage(
        Page<MarketingManagerAdminVO> page,
        @Param("keyword") String keyword,
        @Param("storeId") Long storeId,
        @Param("status") String status);
}
