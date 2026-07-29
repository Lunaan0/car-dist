package com.ruoyi.backend.controller.dist.home;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.dto.DistWechatAdSlotSaveDTO;
import com.ruoyi.backend.entity.vo.DistWechatAdSlotVO;
import com.ruoyi.backend.service.IDistWechatAdSlotService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 分销后台微信小程序流量主广告位管理。 */
@RestController
@RequestMapping("/dist-wechat-ad-slot")
@RequiredArgsConstructor
public class DistWechatAdSlotController {

    private final IDistWechatAdSlotService wechatAdSlotService;

    @PreAuthorize("@ss.hasPermi('dist:wechatAdSlot:list')")
    @GetMapping("/list")
    public Result<IPage<DistWechatAdSlotVO>> list(@RequestParam(defaultValue = "1") Integer pageNum,
                                                   @RequestParam(defaultValue = "10") Integer pageSize,
                                                   @RequestParam(required = false) String slotCode,
                                                   @RequestParam(required = false) String status) {
        return Result.success(wechatAdSlotService.listPage(pageNum, pageSize, slotCode, status));
    }

    @PreAuthorize("@ss.hasPermi('dist:wechatAdSlot:query')")
    @GetMapping("/{id}")
    public Result<DistWechatAdSlotVO> getInfo(@PathVariable Long id) {
        return Result.success(wechatAdSlotService.getDetail(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:wechatAdSlot:add')")
    @Log(title = "微信广告位", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Void> add(@Valid @RequestBody DistWechatAdSlotSaveDTO saveDTO) {
        saveDTO.setId(null);
        wechatAdSlotService.addSlot(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:wechatAdSlot:edit')")
    @Log(title = "微信广告位", businessType = BusinessType.UPDATE)
    @PutMapping
    public Result<Void> edit(@Valid @RequestBody DistWechatAdSlotSaveDTO saveDTO) {
        wechatAdSlotService.updateSlot(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:wechatAdSlot:remove')")
    @Log(title = "微信广告位", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        wechatAdSlotService.removeSlots(ids);
        return Result.success();
    }
}
