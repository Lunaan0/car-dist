package com.ruoyi.backend.controller.dist.catalog;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.CarOrderGiftBatchIssueDTO;
import com.ruoyi.backend.entity.dto.CarOrderGiftIssueDTO;
import com.ruoyi.backend.entity.dto.CarOrderGiftOrderOptionQueryDTO;
import com.ruoyi.backend.entity.dto.CarOrderGiftQueryDTO;
import com.ruoyi.backend.entity.dto.CarOrderGiftSaveDTO;
import com.ruoyi.backend.entity.vo.CarOrderGiftManageVO;
import com.ruoyi.backend.entity.vo.CarOrderGiftOrderOptionVO;
import com.ruoyi.backend.service.CarOrderGiftService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 购车订单配套礼品管理入口。 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/car-order-gift")
public class CarOrderGiftController {

    private final CarOrderGiftService carOrderGiftService;

    @PreAuthorize("@ss.hasPermi('dist:car-gift:list')")
    @GetMapping("/list")
    public Result<IPage<CarOrderGiftManageVO>> list(@Valid CarOrderGiftQueryDTO queryDTO) {
        return Result.success(carOrderGiftService.listPage(queryDTO));
    }

    @PreAuthorize("@ss.hasAnyPermi('dist:car-gift:list,dist:car-gift:add')")
    @GetMapping("/order-options")
    public Result<List<CarOrderGiftOrderOptionVO>> orderOptions(
            @Valid CarOrderGiftOrderOptionQueryDTO queryDTO) {
        return Result.success(carOrderGiftService.listOrderOptions(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:car-gift:add')")
    @Log(title = "订单配套礼品", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Valid @RequestBody CarOrderGiftSaveDTO saveDTO) {
        carOrderGiftService.add(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-gift:edit')")
    @Log(title = "订单配套礼品", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody CarOrderGiftSaveDTO saveDTO) {
        carOrderGiftService.edit(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-gift:remove')")
    @Log(title = "订单配套礼品", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        carOrderGiftService.remove(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-gift:issue')")
    @Log(title = "订单配套礼品发放", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/issue")
    public Result<Void> issue(@PathVariable Long id,
                              @RequestBody(required = false) CarOrderGiftIssueDTO issueDTO) {
        carOrderGiftService.issue(id, issueDTO == null ? null : issueDTO.getIssuedTime());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:car-gift:issue')")
    @Log(title = "订单配套礼品批量发放", businessType = BusinessType.UPDATE)
    @PostMapping("/issue/batch")
    public Result<Void> issueBatch(@Valid @RequestBody CarOrderGiftBatchIssueDTO issueDTO) {
        carOrderGiftService.issueBatch(issueDTO);
        return Result.success();
    }
}
