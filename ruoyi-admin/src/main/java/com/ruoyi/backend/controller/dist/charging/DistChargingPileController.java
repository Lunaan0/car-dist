package com.ruoyi.backend.controller.dist.charging;

import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;
import com.ruoyi.backend.enums.BaseEnum;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import com.ruoyi.backend.service.IDistChargingPileService;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/dist-charging-pile")
@RequiredArgsConstructor
public class DistChargingPileController {

    private final IDistChargingPileService pileService;
    private final IDistChargingStationService stationService;

    @GetMapping("/list")
    public Result<List<PileItemVo>> list(@RequestParam Long stationId) {
        stationService.getVoById(stationId);
        List<PileItemVo> list = pileService.listByStationId(stationId);
        return Result.success(list);
    }

    @GetMapping("/{id}")
    public Result<PileItemVo> getInfo(@PathVariable Long id) {
        return Result.success(pileService.getInfoById(id));
    }

    @GetMapping("/confirm/{pileId}")
    public Result<ChargingConfirmVo> confirm(@PathVariable Long pileId) {
        ChargingConfirmVo vo = pileService.getConfirmInfo(pileId);
        return Result.success(vo);
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @PutMapping
    public Result<Void> edit(@RequestBody ChargingPileAdminSaveDTO saveDTO) {
        DistChargingPile pile = new DistChargingPile();
        BeanUtils.copyProperties(saveDTO, pile);
        pile.setChargeType(resolveEnum(ChargeType.class, saveDTO.getChargeType(), "充电类型不合法"));
        pile.setCurrentType(resolveEnum(CurrentType.class, saveDTO.getCurrentType(), "电流类型不合法"));
        pile.setInterfaceType(resolveEnum(ChargingInterfaceType.class, saveDTO.getInterfaceType(), "接口标准不合法"));
        pile.setStatus(resolvePileStatus(saveDTO.getStatus()));
        pileService.editPile(pile);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        pileService.removePile(ids);
        return Result.success();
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
