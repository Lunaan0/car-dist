package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.backend.entity.dto.DistUserParentBindDTO;
import com.ruoyi.backend.entity.dto.DistUserPermissionResetDTO;
import com.ruoyi.backend.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.backend.entity.vo.DistUserArchiveVO;
import com.ruoyi.backend.entity.vo.DistUserChangeLogVO;
import com.ruoyi.backend.entity.vo.DistUserDashboardVO;
import com.ruoyi.backend.entity.vo.DistUserManageVO;
import com.ruoyi.backend.entity.vo.DistUserOptionVO;
import com.ruoyi.backend.entity.vo.DistPermissionRoleOptionVO;
import com.ruoyi.backend.entity.vo.DistUserTreeNodeVO;

import java.util.List;

/**
 * 分销成员与组织关系管理服务。
 *
 * <p>成员资料、组织上级、行政区域、门店员工标记和权限角色具有不同的变更语义；实现必须保留变更日志，
 * 并在涉及父子关系时同步维护组织闭包表。后台查询还应叠加当前操作人的数据范围限制。</p>
 */
public interface IDistUserService extends IService<DistUser> {

    IPage<DistUserManageVO> listManagePage(DistUserManageQueryDTO query);

    DistUserDashboardVO getDashboard();

    List<DistUserTreeNodeVO> getOrganizationTree();

    DistUserArchiveVO getArchive(Long id);

    DistUser getManageInfo(Long id);

    List<DistUserOptionVO> getParentOptions(Integer level, Long excludeUserId);

    List<DistPermissionRoleOptionVO> getPermissionRoleOptions();

    void addDistUser(DistUserManageSaveDTO dto);

    void editDistUser(DistUserManageSaveDTO dto);

    void updateEmployeeFlag(DistUserEmployeeUpdateDTO dto);

    void bindParent(DistUserParentBindDTO dto);

    void updateRegion(DistUserRegionUpdateDTO dto);

    void updateStatus(DistUserStatusUpdateDTO dto);

    void resetPermission(DistUserPermissionResetDTO dto);

    void removeDistUser(Long[] ids);

    IPage<DistUserChangeLogVO> listChangeLogs(DistUserChangeLogQueryDTO query);

    List<DistUser> getSubordinates(Long userId);

    List<DistUser> traceUpline(Long userId);

    boolean countByPromotionCode(String code);
}
