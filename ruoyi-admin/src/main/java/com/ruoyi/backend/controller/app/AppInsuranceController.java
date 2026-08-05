package com.ruoyi.backend.controller.app;

import com.ruoyi.backend.entity.vo.InsuranceProductVO;
import com.ruoyi.backend.service.ICarInsuranceService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/** App 购车流程中的保险方案查询接口。 */
@Tag(name = "AppInsurance", description = "App 购车保险方案接口")
@RestController
@RequestMapping("/app/insurance")
@RequiredArgsConstructor
public class AppInsuranceController {

    private final ICarInsuranceService carInsuranceService;

    @Operation(summary = "查询可选择的保险产品", description = "仅返回启用的保险产品及产品维护时关联的全部保障项原始配置")
    @GetMapping("/products")
    public AjaxResult products() {
        // 即使保险产品并不按用户差异化配置，也要求登录后查询，避免匿名调用被用作后台产品目录探测。
        getRequiredDistUserId();
        List<InsuranceProductVO> products = carInsuranceService.listEnabledProductsForApp();
        return AjaxResult.success(products);
    }
}
