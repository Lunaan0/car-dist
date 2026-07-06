package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistPermissionRoleQueryDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleSaveDTO;
import com.ruoyi.backend.entity.dto.DistPermissionRoleStatusDTO;
import com.ruoyi.backend.entity.vo.DistPermissionMenuTreeNodeVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleDetailVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleVO;

import java.util.List;

public interface IDistPermissionRoleService {

    IPage<DistPermissionRoleVO> listPage(DistPermissionRoleQueryDTO query);

    DistPermissionRoleDetailVO getDetail(Long id);

    List<DistPermissionRoleOptionVO> listEnabledOptions();

    List<DistPermissionMenuTreeNodeVO> getMenuTree();

    void addRole(DistPermissionRoleSaveDTO dto);

    void updateRole(DistPermissionRoleSaveDTO dto);

    void changeStatus(DistPermissionRoleStatusDTO dto);

    void removeRoles(Long[] ids);
}
