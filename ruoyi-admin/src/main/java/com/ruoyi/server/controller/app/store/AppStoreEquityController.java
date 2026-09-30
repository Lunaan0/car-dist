package com.ruoyi.server.controller.app.store;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.server.entity.vo.AppStoreEquityGrantVO;
import com.ruoyi.server.entity.vo.AppStoreEquitySummaryVO;
import com.ruoyi.server.service.AppStoreEquityService;
import com.ruoyi.common.core.domain.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.ruoyi.server.utils.AppSecurityUtils.getRequiredDistUserId;

/**
 * 门店端股权接口。
 *
 * <p>店长查看当前门店的股权期权数据，包括汇总统计和发放记录分页查询。
 * 所有接口均限定当前店长所属门店，避免跨门店数据泄露。</p>
 */
@Tag(name = "门店端股权", description = "店长查看门店股权期权数据")
@RestController
@RequestMapping("/app/store/equity")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AppStoreEquityController {

    private final AppStoreEquityService appStoreEquityService;

    @Operation(summary = "查询门店股权汇总", description = "根据当前店长登录态返回其所属门店的股权、期权、份额总额及发放记录统计。")
    @GetMapping("/summary")
    public AjaxResult summary() {
        AppStoreEquitySummaryVO summary = appStoreEquityService.getEquitySummary(getRequiredDistUserId());
        return AjaxResult.success(summary);
    }

    @Operation(summary = "查询门店股权发放记录", description = "根据当前店长登录态分页返回其所属门店的股权发放记录，按生效日期、创建时间和记录编号倒序排列。")
    @GetMapping("/grants")
    public AjaxResult grants(
        @Parameter(description = "页码，默认1") @RequestParam(defaultValue = "1") Integer pageNum,
        @Parameter(description = "每页大小，默认20") @RequestParam(defaultValue = "20") Integer pageSize) {
        IPage<AppStoreEquityGrantVO> page = appStoreEquityService.listGrants(getRequiredDistUserId(), pageNum, pageSize);
        return AjaxResult.success(page);
    }
}
