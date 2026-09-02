package com.ruoyi.backend.controller.dist.charging;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import com.ruoyi.backend.entity.vo.ChargingStationAdminVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.entity.vo.ChargingPileRealtimeVO;
import com.ruoyi.backend.service.IDistChargingPileRealtimeService;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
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

@RestController
@RequestMapping("/dist-admin/charging")
@RequiredArgsConstructor
public class DistChargingAdminController {

    private final IDistChargingStationService chargingStationService;
    private final IDistChargingPileService chargingPileService;
    private final IDistChargingPileRealtimeService chargingPileRealtimeService;

    @PreAuthorize("@ss.hasPermi('dist:charging:list')")
    @GetMapping("/station/list")
    public Result<IPage<ChargingStationAdminVo>> listStations(ChargingStationAdminPageDTO queryDTO) {
        return Result.success(chargingStationService.listAdminPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:query')")
    @GetMapping("/station/{id}")
    public Result<ChargingStationAdminVo> getStationInfo(@PathVariable Long id) {
        return Result.success(chargingStationService.getAdminInfoById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:add')")
    @Log(title = "充电站管理", businessType = BusinessType.INSERT)
    @PostMapping("/station")
    public Result<Void> addStation(@Valid @RequestBody ChargingStationAdminSaveDTO saveDTO) {
        chargingStationService.addStation(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @Log(title = "充电站管理", businessType = BusinessType.UPDATE)
    @PutMapping("/station")
    public Result<Void> editStation(@Valid @RequestBody ChargingStationAdminSaveDTO saveDTO) {
        chargingStationService.editStation(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:remove')")
    @Log(title = "充电站管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/station/{ids}")
    public Result<Void> removeStation(@PathVariable Long[] ids) {
        chargingStationService.removeStation(ids);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:query')")
    @GetMapping("/station/{stationId}/piles")
    public Result<List<PileItemVo>> listPiles(@PathVariable Long stationId) {
        return Result.success(chargingPileService.listByStationId(stationId));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:add')")
    @Log(title = "充电桩管理", businessType = BusinessType.INSERT)
    @PostMapping("/pile")
    public Result<Void> addPile(@Valid @RequestBody ChargingPileAdminSaveDTO saveDTO) {
        chargingPileService.addPile(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @Log(title = "充电桩管理", businessType = BusinessType.UPDATE)
    @PutMapping("/pile")
    public Result<Void> editPile(@Valid @RequestBody ChargingPileAdminSaveDTO saveDTO) {
        chargingPileService.editPile(saveDTO);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:remove')")
    @Log(title = "充电桩管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/pile/{ids}")
    public Result<Void> removePile(@PathVariable Long[] ids) {
        chargingPileService.removePile(ids);
        return Result.success();
    }

    /**
     * 获取充电桩实时数据。
     *
     * <p>优先返回上次保存的实时数据；若无记录，则从充电桩表取额定参数作为默认值。</p>
     *
     * @param pileId 充电桩主键
     * @return 实时数据或默认数据
     */
    @PreAuthorize("@ss.hasPermi('dist:charging:query')")
    @GetMapping("/pile/{pileId}/realtime")
    public Result<ChargingPileRealtimeVO> getPileRealtime(@PathVariable Long pileId) {
        return Result.success(chargingPileRealtimeService.getRealtimeView(pileId));
    }

    /**
     * 保存或更新充电桩实时数据。
     *
     * <p>根据 pileId 查找已有记录，存在则更新，不存在则新增。</p>
     *
     * @param realtime 实时数据（pileId 必填）
     */
    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @Log(title = "充电桩实时数据", businessType = BusinessType.UPDATE)
    @PutMapping("/pile/realtime")
    public Result<Void> updatePileRealtime(@RequestBody DistChargingPileRealtime realtime) {
        chargingPileRealtimeService.saveOrUpdateRealtime(realtime);
        return Result.success();
    }

}
