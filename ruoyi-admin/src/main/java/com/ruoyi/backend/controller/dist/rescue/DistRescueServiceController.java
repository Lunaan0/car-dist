package com.ruoyi.backend.controller.dist.rescue;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.backend.entity.domain.DistRescueService;
import com.ruoyi.backend.entity.vo.DistRescueServiceManageVO;
import com.ruoyi.backend.entity.vo.ServiceTechnicianSkillOptionVO;
import com.ruoyi.backend.service.IDistServiceTechnicianService;
import com.ruoyi.backend.service.IDistRescueServiceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/rescue/service")
@RequiredArgsConstructor
public class DistRescueServiceController {

    private final IDistRescueServiceService rescueServiceService;
    private final IDistServiceTechnicianService serviceTechnicianService;

    /**
     * 后台救援服务配置所用的技能选项。App 端同名接口使用 App 登录态，管理端不能直接复用。
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:list')")
    @GetMapping("/skill-options")
    public Result<List<ServiceTechnicianSkillOptionVO>> skillOptions() {
        Set<String> supportedDomains = Set.of("RESCUE", "SPECIAL");
        List<ServiceTechnicianSkillOptionVO> options = serviceTechnicianService.listSkillOptions().stream()
            .filter(item -> supportedDomains.contains(item.getServiceDomain()))
            .toList();
        return Result.success(options);
    }

    /**
     * 分页查询救援服务
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:list')")
    @GetMapping("/list")
    public Result<IPage<DistRescueServiceManageVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                  @RequestParam(defaultValue = "10") Integer pageSize,
                                                  @RequestParam(required = false) String serviceName,
                                                  @RequestParam(required = false) String status) {
        IPage<DistRescueServiceManageVO> result = rescueServiceService.listPage(pageNum, pageSize, serviceName, status);
        return Result.success(result);
    }

    /**
     * 不分页查询救援服务列表
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:list')")
    @GetMapping("/all")
    public Result<List<DistRescueServiceManageVO>> all(@RequestParam(required = false) String serviceName,
                                                @RequestParam(required = false) String status) {
        List<DistRescueServiceManageVO> list = rescueServiceService.listManageAll(serviceName, status);
        return Result.success(list);
    }

    /**
     * 根据ID查询救援服务
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:query')")
    @GetMapping("/{id}")
    public Result<DistRescueServiceManageVO> getInfo(@PathVariable Long id) {
        return Result.success(rescueServiceService.getManageInfo(id));
    }

    /**
     * 新增救援服务
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:add')")
    @Log(title = "救援服务", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody DistRescueService entity) {
        rescueServiceService.addService(entity);
        return Result.success();
    }

    /**
     * 修改救援服务
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:edit')")
    @Log(title = "救援服务", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistRescueService entity) {
        rescueServiceService.editService(entity);
        return Result.success();
    }

    /**
     * 删除救援服务
     */
    @PreAuthorize("@ss.hasPermi('rescue:service:remove')")
    @Log(title = "救援服务", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        rescueServiceService.removeService(ids);
        return Result.success();
    }
}
