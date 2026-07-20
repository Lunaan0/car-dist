package com.ruoyi.backend.controller.app.saleman;

import com.ruoyi.backend.entity.vo.SalesmanHomeRawVO;
import com.ruoyi.backend.service.SalesmanHomeService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.backend.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * App 业务员工作台入口。
 *
 * <p>业务员首页属于独立业务域，因此 Controller 保留在 saleman 包中。旧版 App 已经使用
 * {@code /app/workbench/home}，这里同时保留该地址作为兼容入口；新客户端统一使用
 * {@code /app/salesman/home}。两个地址复用同一原始数据查询服务，不重复维护查询逻辑。</p>
 */
@Tag(name = "SalesmanHome", description = "App 业务员首页原始数据接口")
@RestController
@RequestMapping({"/app/salesman", "/app/workbench"})
@RequiredArgsConstructor
public class SalesmanHomeController {

    private final SalesmanHomeService salesmanHomeService;

    @Operation(summary = "查询业务员首页原始数据", description = "查询当前业务员归属的原始业务记录和提醒配置，不返回页面按钮或展示文案。")
    @GetMapping("/home")
    public AjaxResult getHome() {
        SalesmanHomeRawVO homeRawData = salesmanHomeService.getHomeRawData(getRequiredDistUserId());
        if (homeRawData == null) {
            return AjaxResult.error("用户不存在");
        }
        return AjaxResult.success(homeRawData);
    }
}
