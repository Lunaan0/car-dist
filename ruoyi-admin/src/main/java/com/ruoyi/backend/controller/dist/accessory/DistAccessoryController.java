package com.ruoyi.backend.controller.dist.accessory;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.vo.DistAccessoryManageVO;
import com.ruoyi.backend.entity.dto.DistAccessoryAdminSaveDTO;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryAdjustDTO;
import com.ruoyi.backend.entity.dto.StoreAccessoryInventoryQueryDTO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryFlowVO;
import com.ruoyi.backend.entity.vo.StoreAccessoryInventoryVO;
import com.ruoyi.backend.enums.CategoryType;
import com.ruoyi.backend.service.IDistAccessoryService;
import com.ruoyi.backend.service.StoreAccessoryInventoryService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;
import jakarta.servlet.http.HttpServletResponse;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/dist-accessory")
@RequiredArgsConstructor
public class DistAccessoryController {

    private final IDistAccessoryService distAccessoryService;
    private final StoreAccessoryInventoryService storeAccessoryInventoryService;

    @PreAuthorize("@ss.hasPermi('dist:accessory:list')")
    @GetMapping("/list")
    public Result<IPage<DistAccessoryManageVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                             @RequestParam(defaultValue = "10") Integer pageSize,
                                             @RequestParam(required = false) String accessoryName,
                                             @RequestParam(required = false) Integer categoryType,
                                             @RequestParam(required = false) String status) {
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setPageNum(pageNum);
        pageDTO.setPageSize(pageSize);
        pageDTO.setAccessoryName(accessoryName);
        if (categoryType != null) {
            pageDTO.setCategoryType(CategoryType.getByCode(categoryType));
        }
        pageDTO.setStatus(status);
        IPage<DistAccessoryManageVO> result = distAccessoryService.listManagePage(pageDTO);
        return Result.success(result);
    }

    @Log(title = "配件管理", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('dist:accessory:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response,
                       @RequestParam(required = false) String accessoryName,
                       @RequestParam(required = false) Integer categoryType,
                       @RequestParam(required = false) String status) throws Exception {
        // 前端通用下载方法以 POST 表单提交筛选条件；导出结果必须与当前列表筛选口径一致。
        DistAccessoryPageDTO pageDTO = new DistAccessoryPageDTO();
        pageDTO.setAccessoryName(accessoryName);
        pageDTO.setCategoryType(categoryType == null ? null : CategoryType.getByCode(categoryType));
        pageDTO.setStatus(status);
        List<DistAccessory> list = distAccessoryService.listExportData(pageDTO);
        String fileName = URLEncoder.encode("配件数据", StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName + ".xlsx");
        ExcelUtil<DistAccessory> util = new ExcelUtil<>(DistAccessory.class);
        util.exportExcel(response, list, "配件数据");
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:query')")
    @GetMapping(value = "/{id}")
    public Result<DistAccessoryManageVO> getInfo(@PathVariable Long id) {
        return Result.success(distAccessoryService.getManageInfo(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:list')")
    @GetMapping("/store-inventory")
    public Result<IPage<StoreAccessoryInventoryVO>> listStoreInventory(@RequestParam Long storeId,
                                                                         @Validated StoreAccessoryInventoryQueryDTO queryDTO) {
        return Result.success(storeAccessoryInventoryService.listInventory(storeId, queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:list')")
    @GetMapping("/store-inventory/flows")
    public Result<IPage<StoreAccessoryInventoryFlowVO>> listStoreInventoryFlows(@RequestParam Long storeId,
                                                                                   @Validated StoreAccessoryInventoryQueryDTO queryDTO) {
        return Result.success(storeAccessoryInventoryService.listFlows(storeId, queryDTO.getAccessoryId(), queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:edit')")
    @Log(title = "门店配件库存", businessType = BusinessType.UPDATE)
    @PutMapping("/store-inventory/{storeId}/{accessoryId}/adjust")
    public Result<Void> adjustStoreInventory(@PathVariable Long storeId, @PathVariable Long accessoryId,
                                              @Validated @RequestBody StoreAccessoryInventoryAdjustDTO adjustDTO) {
        storeAccessoryInventoryService.adjustForAdmin(storeId, accessoryId, adjustDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:add')")
    @Log(title = "配件管理", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Validated @RequestBody DistAccessoryAdminSaveDTO saveDTO) {
        distAccessoryService.addDistAccessory(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:edit')")
    @Log(title = "配件管理", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Validated @RequestBody DistAccessoryAdminSaveDTO saveDTO) {
        distAccessoryService.editDistAccessory(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:accessory:remove')")
    @Log(title = "配件管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        distAccessoryService.removeDistAccessory(ids);
        return Result.success();
    }

}
