package com.ruoyi.backend.controller.dist.charging;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.BaseEnum;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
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

    @PreAuthorize("@ss.hasPermi('dist:charging:list')")
    @GetMapping("/station/list")
    public Result<IPage<ChargingStationVo>> listStations(ChargingStationAdminPageDTO queryDTO) {
        return Result.success(chargingStationService.listAdminPage(queryDTO));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:query')")
    @GetMapping("/station/{id}")
    public Result<DistChargingStation> getStationInfo(@PathVariable Long id) {
        return Result.success(chargingStationService.getAdminInfoById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:add')")
    @Log(title = "充电站管理", businessType = BusinessType.INSERT)
    @PostMapping("/station")
    public Result<Void> addStation(@RequestBody ChargingStationAdminSaveDTO saveDTO) {
        chargingStationService.addStation(toStation(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @Log(title = "充电站管理", businessType = BusinessType.UPDATE)
    @PutMapping("/station")
    public Result<Void> editStation(@RequestBody ChargingStationAdminSaveDTO saveDTO) {
        chargingStationService.editStation(toStation(saveDTO));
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
    public Result<Void> addPile(@RequestBody ChargingPileAdminSaveDTO saveDTO) {
        chargingPileService.addPile(toPile(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @Log(title = "充电桩管理", businessType = BusinessType.UPDATE)
    @PutMapping("/pile")
    public Result<Void> editPile(@RequestBody ChargingPileAdminSaveDTO saveDTO) {
        chargingPileService.editPile(toPile(saveDTO));
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:remove')")
    @Log(title = "充电桩管理", businessType = BusinessType.DELETE)
    @DeleteMapping("/pile/{ids}")
    public Result<Void> removePile(@PathVariable Long[] ids) {
        chargingPileService.removePile(ids);
        return Result.success();
    }

    private DistChargingStation toStation(ChargingStationAdminSaveDTO saveDTO) {
        DistChargingStation station = new DistChargingStation();
        BeanUtils.copyProperties(saveDTO, station);
        station.setOperatorType(resolveEnum(ChargingOperatorType.class, saveDTO.getOperatorType(), "运营类型不合法"));
        return station;
    }

    private DistChargingPile toPile(ChargingPileAdminSaveDTO saveDTO) {
        DistChargingPile pile = new DistChargingPile();
        BeanUtils.copyProperties(saveDTO, pile);
        pile.setChargeType(resolveEnum(ChargeType.class, saveDTO.getChargeType(), "充电类型不合法"));
        pile.setCurrentType(resolveEnum(CurrentType.class, saveDTO.getCurrentType(), "电流类型不合法"));
        pile.setInterfaceType(resolveEnum(ChargingInterfaceType.class, saveDTO.getInterfaceType(), "接口标准不合法"));
        pile.setStatus(resolvePileStatus(saveDTO.getStatus()));
        return pile;
    }

    private PileStatus resolvePileStatus(Integer status) {
        if (status == null) {
            return null;
        }
        PileStatus value = PileStatus.getByCode(status);
        if (value == null) {
            throw new ServiceException("设备状态不合法");
        }
        return value;
    }

    private <E extends Enum<E> & BaseEnum<Integer>> E resolveEnum(Class<E> enumClass, Integer code, String errorMessage) {
        if (code == null) {
            return null;
        }
        E value = EnumUtils.getByCode(enumClass, code);
        if (value == null) {
            throw new ServiceException(errorMessage);
        }
        return value;
    }
}
