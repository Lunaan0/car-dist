package com.ruoyi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistPermissionRole;
import com.ruoyi.backend.entity.vo.DistPermissionMenuTreeNodeVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleDetailVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DistPermissionRoleMapper extends BaseMapper<DistPermissionRole> {

    IPage<DistPermissionRoleVO> selectPageList(Page<DistPermissionRoleVO> page,
                                               @Param("keyword") String keyword,
                                               @Param("status") String status,
                                               @Param("level") Integer level,
                                               @Param("roleType") String roleType,
                                               @Param("dataScope") String dataScope);

    DistPermissionRoleDetailVO selectDetail(@Param("id") Long id);

    List<DistPermissionRoleOptionVO> selectEnabledOptions();

    List<DistPermissionMenuTreeNodeVO> selectDistMenuNodes();

    List<Long> selectCheckedMenuIds(@Param("roleId") Long roleId);

    List<Long> selectScopeUserIds(@Param("roleId") Long roleId);

    Long countBoundUsers(@Param("roleId") Long roleId);
}
