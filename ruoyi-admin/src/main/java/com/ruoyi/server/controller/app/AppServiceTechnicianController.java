package com.ruoyi.server.controller.app;

import com.ruoyi.server.entity.dto.ServiceTechnicianApplyDTO;
import com.ruoyi.server.entity.dto.TechnicianLocationUpdateDTO;
import com.ruoyi.server.service.IDistServiceTechnicianService;
import com.ruoyi.server.service.ServiceTechnicianCertificateService;
import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** App 技师入驻。账号注册与技师资质申请分开，避免把普通车主账号误授予接单权限。 */
@Tag(name = "AppServiceTechnician", description = "App 服务技师注册与档案接口")
@RestController
@RequestMapping("/app/service-technician")
@RequiredArgsConstructor
public class AppServiceTechnicianController {
    private final IDistServiceTechnicianService technicianService;
    private final ServiceTechnicianCertificateService technicianCertificateService;

    @Operation(summary = "提交服务技师申请", description = "当前 App 用户提交上门维保或道路救援资质，资料每次修改后都需要后台重新审核。")
    @PostMapping("/application")
    public AjaxResult apply(@Valid @RequestBody ServiceTechnicianApplyDTO dto) {
        Long userId = getRequiredDistUserId();
        technicianCertificateService.validateApplicationCertificates(userId, dto);
        return AjaxResult.success(technicianService.apply(userId, dto));
    }

    @Operation(summary = "查询我的技师申请", description = "返回当前账号的审核状态、接单状态和原始资质字段。")
    @GetMapping("/profile")
    public AjaxResult profile() { return AjaxResult.success(technicianService.getMyProfile(getRequiredDistUserId())); }

    @Operation(summary = "上报技师当前位置", description = "审核通过的技师在处理救援订单期间上报 GCJ-02 坐标，供车主查看实时进度和计算预计到达时间。")
    @PostMapping("/location")
    public AjaxResult updateLocation(@Valid @RequestBody TechnicianLocationUpdateDTO dto) {
        technicianService.updateCurrentLocation(getRequiredDistUserId(), dto);
        return AjaxResult.success();
    }

    @Operation(summary = "查询技师可选技能", description = "返回技师注册页面的标准技能编码、名称和所属服务域，提交申请时必须使用返回的技能编码。")
    @GetMapping("/skill-options")
    public AjaxResult skillOptions() { return AjaxResult.success(technicianService.listSkillOptions()); }

    @Operation(summary = "查询技师申请类别", description = "返回技师申请页面可选择的技能分组、服务域及对应标准技能编码。")
    @GetMapping("/application-types")
    public AjaxResult applicationTypes() { return AjaxResult.success(technicianService.listApplicationTypes()); }
}
