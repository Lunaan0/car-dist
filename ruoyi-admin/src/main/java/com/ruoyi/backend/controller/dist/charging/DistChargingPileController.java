package com.ruoyi.backend.controller.dist.charging;

import com.ruoyi.backend.entity.domain.DistChargingOrder;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.common.core.domain.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/dist-charging-pile")
@RequiredArgsConstructor
public class DistChargingPileController {

    private final IDistChargingPileService pileService;

    /**
     * 根据充电站ID查询桩列表
     */
    @GetMapping("/list")
    public Result<List<PileItemVo>> list(@RequestParam Long stationId) {
        List<PileItemVo> list = pileService.listByStationId(stationId);
        return Result.success(list);
    }

    /**
     * 根据ID查询充电桩
     */
    @GetMapping("/{id}")
    public Result<PileItemVo> getInfo(@PathVariable Long id) {
        return Result.success(pileService.getInfoById(id));
    }

    /**
     * 充电确认页 — 根据桩ID返回确认信息
     */
    @GetMapping("/confirm/{pileId}")
    public Result<ChargingConfirmVo> confirm(@PathVariable Long pileId) {
        ChargingConfirmVo vo = pileService.getConfirmInfo(pileId);
        return Result.success(vo);
    }

    /**
     * 修改充电桩
     */
    @PutMapping
    public Result<Void> edit(@RequestBody DistChargingPile pile) {
        pileService.editPile(pile);
        return Result.success();
    }

    /**
     * 删除充电桩
     */
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        pileService.removePile(ids);
        return Result.success();
    }
}