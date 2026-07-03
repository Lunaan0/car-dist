package com.ruoyi.backend.controller.dist.charging;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.common.core.domain.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 充电站表 前端控制器
 * </p>
 *
 * @author author
 * @since 2026-07-01
 */
@RestController
@RequestMapping("/dist-charging-station")
@RequiredArgsConstructor
public class DistChargingStationController {
    private final IDistChargingStationService chargingStationService;

    @GetMapping("/detail/{id}")
    public Result<ChargingStationDetailVo> getStationDetail(@PathVariable Long id){
        ChargingStationDetailVo vo = chargingStationService.getStationDetail(id);
        return Result.success(vo);
    }

    @GetMapping("/all")
    public Result<ChargingAllStatsVo> allInfo() {
        ChargingAllStatsVo vo = chargingStationService.allInfo();
        return Result.success(vo);
    }

    /**
     * 分页查询充电站
     */
    @PostMapping("/list")
    public Result<IPage<ChargingStationVo>> list(@RequestBody ChargingStationPageDTO pageDTO) {
        IPage<ChargingStationVo> result = chargingStationService.listPage(pageDTO);
        return Result.success(result);
    }

    /**
     * 根据ID查询充电站
     */
    @GetMapping("/{id}")
    public Result<ChargingStationVo> getInfo(@PathVariable Long id) {
        return Result.success(chargingStationService.getVoById(id));
    }

    /**
     * 修改充电站
     */
    @PutMapping
    public Result<Void> edit(@RequestBody DistChargingStation station) {
        chargingStationService.editStation(station);
        return Result.success();
    }

    /**
     * 删除充电站
     */
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        chargingStationService.removeStation(ids);
        return Result.success();
    }
}