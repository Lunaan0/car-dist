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

/**
 * 分销后台自定义权限角色管理服务。
 *
 * <p>角色同时定义菜单功能权限和组织数据范围，两者彼此独立：菜单决定能否进入功能，
 * 数据范围决定进入功能后可以读取哪些组织数据。所有写操作仅允许总部账号执行。</p>
 */
public interface IDistPermissionRoleService {

    /** @param query 筛选和分页条件 @return 权限角色分页数据 */
    IPage<DistPermissionRoleVO> listPage(DistPermissionRoleQueryDTO query);

    /** @param id 角色主键 @return 角色、菜单、组织范围及区域范围的完整编辑数据 */
    DistPermissionRoleDetailVO getDetail(Long id);

    /** @return 可绑定给分销成员的启用角色选项 */
    List<DistPermissionRoleOptionVO> listEnabledOptions();

    /** @return 分销后台可授权菜单的树形结构 */
    List<DistPermissionMenuTreeNodeVO> getMenuTree();

    /**
     * 新增角色及其菜单、数据范围关联。
     *
     * @param dto 完整角色配置；自定义组织范围和自定义区域范围互斥
     */
    void addRole(DistPermissionRoleSaveDTO dto);

    /**
     * 更新角色并用最新配置重建关联关系。
     *
     * @param dto 含角色主键的完整角色配置
     */
    void updateRole(DistPermissionRoleSaveDTO dto);

    /** @param dto 含角色主键及目标启停状态的请求 */
    void changeStatus(DistPermissionRoleStatusDTO dto);

    /**
     * 删除未绑定分销成员的角色。
     *
     * @param ids 待删除角色主键数组；已绑定成员的角色拒绝删除
     */
    void removeRoles(Long[] ids);
}
