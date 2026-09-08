package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistUserChangeLogQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserEmployeeUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserManageQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserManageSaveDTO;
import com.ruoyi.backend.entity.dto.DistUserParentBindDTO;
import com.ruoyi.backend.entity.dto.DistUserPasswordResetDTO;
import com.ruoyi.backend.entity.dto.DistUserRegionUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserStatusUpdateDTO;
import com.ruoyi.backend.entity.dto.DistUserTreeChildrenQueryDTO;
import com.ruoyi.backend.entity.dto.DistUserTreeSearchQueryDTO;
import com.ruoyi.backend.entity.vo.DistUserArchiveVO;
import com.ruoyi.backend.entity.vo.DistUserChangeLogVO;
import com.ruoyi.backend.entity.vo.DistUserDashboardVO;
import com.ruoyi.backend.entity.vo.DistUserManageVO;
import com.ruoyi.backend.entity.vo.DistUserOptionVO;
import com.ruoyi.backend.entity.vo.DistUserTreeNodeVO;
import com.ruoyi.backend.entity.vo.DistUserTreeLoadVO;
import com.ruoyi.backend.entity.vo.DistUserTreeSearchVO;
import com.ruoyi.backend.service.AppTokenService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.backend.service.RegionalAgentOrganizationService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-user")
public class DistUserController {

    private final IDistUserService distUserService;
    private final AppTokenService appTokenService;
    private final RegionalAgentOrganizationService regionalAgentOrganizationService;

    /** 保留旧版单元测试及手工组装代码使用的两参数构造器。 */
    public DistUserController(IDistUserService distUserService, AppTokenService appTokenService) {
        this(distUserService, appTokenService, null);
    }

    @Autowired
    public DistUserController(IDistUserService distUserService, AppTokenService appTokenService,
                              RegionalAgentOrganizationService regionalAgentOrganizationService) {
        this.distUserService = distUserService;
        this.appTokenService = appTokenService;
        this.regionalAgentOrganizationService = regionalAgentOrganizationService;
    }

    @PreAuthorize("@ss.hasPermi('dist:user:list')")
    @PostMapping("/list")
    public Result<IPage<DistUserManageVO>> list(@RequestBody(required = false) DistUserManageQueryDTO query) {
        return Result.success(distUserService.listManagePage(query == null ? new DistUserManageQueryDTO() : query));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/dashboard")
    public Result<DistUserDashboardVO> dashboard() {
        return Result.success(distUserService.getDashboard());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/tree")
    public Result<List<DistUserTreeNodeVO>> tree() {
        return Result.success(distUserService.getOrganizationTree());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/tree/entry")
    public Result<DistUserTreeLoadVO> treeEntry() {
        return Result.success(distUserService.getOrganizationTreeEntry());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/tree/children")
    public Result<List<DistUserTreeNodeVO>> treeChildren(DistUserTreeChildrenQueryDTO query) {
        return Result.success(distUserService.getOrganizationTreeChildren(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @PostMapping("/tree/search")
    public Result<DistUserTreeSearchVO> treeSearch(@RequestBody DistUserTreeSearchQueryDTO query) {
        return Result.success(distUserService.searchOrganizationTree(query));
    }

    /** 手动触发一次区域代理上级和门店归属重算，便于主体/账号补齐后立即生效。 */
    @Log(title = "刷新区域代理组织关系", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PostMapping("/organization/refresh")
    public Result<?> refreshOrganization() {
        if (regionalAgentOrganizationService == null) {
            return Result.error("区域组织刷新服务未配置");
        }
        return Result.success(regionalAgentOrganizationService.refreshRegionalAgentParents());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/archive/{id}")
    public Result<DistUserArchiveVO> archive(@PathVariable Long id) {
        return Result.success(distUserService.getArchive(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/parent-options")
    public Result<List<DistUserOptionVO>> parentOptions(@RequestParam Integer level,
                                                        @RequestParam(required = false) Long excludeUserId) {
        return Result.success(distUserService.getParentOptions(level, excludeUserId));
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/store-referrer-options")
    public Result<List<DistUserOptionVO>> storeReferrerOptions() {
        return Result.success(distUserService.getStoreReferrerOptions());
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @GetMapping("/{id}")
    public Result<DistUserManageVO> getInfo(@PathVariable Long id) {
        return Result.success(distUserService.getManageInfo(id));
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.INSERT)
    @PreAuthorize("@ss.hasPermi('dist:user:add')")
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistUserManageSaveDTO dto) {
        distUserService.addDistUser(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistUserManageSaveDTO dto) {
        distUserService.editDistUser(dto);
        return Result.success();
    }

    @Log(title = "分销用户密码管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/password")
    public Result<Void> resetPassword(@Valid @RequestBody DistUserPasswordResetDTO dto) {
        distUserService.resetAppPassword(dto);
        // 密码变更后立即撤销旧会话，避免已经登录的设备继续使用旧凭据对应的登录态。
        appTokenService.forceLogout(dto.getId());
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/employee")
    public Result<Void> updateEmployeeFlag(@Valid @RequestBody DistUserEmployeeUpdateDTO dto) {
        distUserService.updateEmployeeFlag(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/parent")
    public Result<Void> bindParent(@Valid @RequestBody DistUserParentBindDTO dto) {
        distUserService.bindParent(dto);
        return Result.success();
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/region")
    public Result<Void> updateRegion(@Valid @RequestBody DistUserRegionUpdateDTO dto) {
        distUserService.updateRegion(dto);
        return Result.success();
    }


    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PutMapping("/status")
    public Result<Void> updateStatus(@Valid @RequestBody DistUserStatusUpdateDTO dto) {
        distUserService.updateStatus(dto);
        return Result.success();
    }

    /**
     * 撤销指定用户当前的 App 登录态。App 客户端下次发起接口请求或重新回到前台后，
     * 会因 token 失效跳转登录页；服务端无法主动操控已打开小程序的页面路由。
     */
    @Log(title = "六级组织架构管理", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:user:edit')")
    @PostMapping("/{id}/force-logout")
    public Result<Void> forceLogout(@PathVariable Long id) {
        // getManageInfo 会同时校验目标成员存在性和当前操作者的数据范围，
        // 不能直接 getById，否则拥有编辑权限的下级账号可使其他组织成员强制下线。
        distUserService.getManageInfo(id);
        appTokenService.forceLogout(id);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:user:query')")
    @PostMapping("/change-log/list")
    public Result<IPage<DistUserChangeLogVO>> changeLogList(@RequestBody(required = false) DistUserChangeLogQueryDTO query) {
        return Result.success(distUserService.listChangeLogs(query == null ? new DistUserChangeLogQueryDTO() : query));
    }

    @Log(title = "六级组织架构管理", businessType = BusinessType.DELETE)
    @PreAuthorize("@ss.hasPermi('dist:user:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distUserService.removeDistUser(ids);
        return Result.success();
    }
}
