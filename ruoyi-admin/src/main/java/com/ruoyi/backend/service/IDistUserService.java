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
