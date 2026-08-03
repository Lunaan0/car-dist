package com.ruoyi.backend.controller;

import java.util.List;

import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.vo.DistStoreManageVo;
import com.ruoyi.backend.entity.vo.DistStoreDetailVO;
import com.ruoyi.backend.entity.vo.DistStoreOptionVO;
import jakarta.servlet.http.HttpServletResponse;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.RegionQualificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dist-store")
@RequiredArgsConstructor
public class DistStoreController {

    private final IDistStoreService distStoreService;
    private final RegionQualificationService regionQualificationService;

    @PreAuthorize("@ss.hasPermi('dist:store:list')")
    @PostMapping("/list")
    public Result<IPage<DistStoreManageVo>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                 @RequestParam(defaultValue = "10") Integer pageSize,
                                                 @RequestParam(required = false) String storeName,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String contractStatus) {
        IPage<DistStoreManageVo> result = distStoreService.listPage(pageNum, pageSize, storeName, status, contractStatus);
        return Result.success(result);
    }

    @Log(title = "分销门店管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:store:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response) {
        List<DistStore> list = distStoreService.getAll();
        ExcelUtil<DistStore> util = new ExcelUtil<>(DistStore.class);
        util.exportExcel(response, list, "分销门店数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:store:query')")
    @GetMapping("/{id}")
    public Result<DistStoreDetailVO> getInfo(@PathVariable Long id) {
        return Result.success(distStoreService.getManageInfo(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:store:add')")
    @Log(title = "分销门店管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody DistStore distStore) {
        distStoreService.addDistStore(distStore);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:edit')")
    @Log(title = "分销门店管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistStore distStore) {
        distStoreService.editDistStore(distStore);
        // 区县控制状态或结构化地址变化后立即重算，达标后只升级不降级。
        regionQualificationService.evaluateProvinceByStore(distStore.getId());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:remove')")
    @Log(title = "分销门店管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distStoreService.removeDistStore(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:store:query')")
    @GetMapping("/all")
    public Result<List<DistStoreOptionVO>> getAll() {
        return Result.success(distStoreService.listOptions());
    }
}
