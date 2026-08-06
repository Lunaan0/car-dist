package com.ruoyi.backend.controller.dist;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.OwnerSalesmanAttributionAdjustDTO;
import com.ruoyi.backend.entity.dto.OwnerSalesmanAttributionQueryDTO;
import com.ruoyi.backend.entity.vo.OwnerSalesmanAttributionVO;
import com.ruoyi.backend.entity.vo.OwnerSalesmanOptionVO;
import com.ruoyi.backend.service.OwnerSalesmanAttributionService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 车主分佣业务员归属后台管理接口。 */
@RestController
@RequestMapping("/dist/owner-salesman-attribution")
@RequiredArgsConstructor
public class OwnerSalesmanAttributionController {

    private final OwnerSalesmanAttributionService attributionService;

    @PreAuthorize("@ss.hasPermi('dist:owner-attribution:list')")
    @PostMapping("/list")
    public Result<IPage<OwnerSalesmanAttributionVO>> list(
        @RequestBody(required = false) OwnerSalesmanAttributionQueryDTO query) {
        return Result.success(attributionService.listManagePage(query));
    }

    @PreAuthorize("@ss.hasPermi('dist:owner-attribution:list')")
    @GetMapping("/salesman-options")
    public Result<List<OwnerSalesmanOptionVO>> salesmanOptions(
        @RequestParam(required = false) String keyword) {
        return Result.success(attributionService.listActiveSalesmanOptions(keyword));
    }

    @Log(title = "车主分佣业务员归属", businessType = BusinessType.UPDATE)
    @PreAuthorize("@ss.hasPermi('dist:owner-attribution:edit')")
    @PutMapping
    public Result<Void> adjust(@Valid @RequestBody OwnerSalesmanAttributionAdjustDTO dto) {
        attributionService.adjustByAdmin(dto);
        return Result.success();
    }
}
