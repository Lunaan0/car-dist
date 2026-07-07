package com.ruoyi.backend.controller.dist.charging;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;
import com.ruoyi.backend.enums.BaseEnum;
import com.ruoyi.backend.enums.ChargingOperatorType;
import com.ruoyi.backend.service.IDistChargingStationService;
import com.ruoyi.backend.utils.EnumUtils;
import com.ruoyi.common.core.domain.Result;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;

@RestController
@RequestMapping("/dist-charging-station")
@RequiredArgsConstructor
public class DistChargingStationController {

    private final IDistChargingStationService chargingStationService;

    @GetMapping("/detail/{id}")
    public Result<ChargingStationDetailVo> getStationDetail(@PathVariable Long id) {
        ChargingStationDetailVo vo = chargingStationService.getStationDetail(id);
        return Result.success(vo);
    }

    @GetMapping("/all")
    public Result<ChargingAllStatsVo> allInfo() {
        ChargingAllStatsVo vo = chargingStationService.allInfo();
        return Result.success(vo);
    }

    @PostMapping("/list")
    public Result<IPage<ChargingStationVo>> list(@RequestBody ChargingStationPageDTO pageDTO) {
        IPage<ChargingStationVo> result = chargingStationService.listPage(pageDTO);
        return Result.success(result);
    }

    @GetMapping("/{id}")
    public Result<ChargingStationVo> getInfo(@PathVariable Long id) {
        return Result.success(chargingStationService.getVoById(id));
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:edit')")
    @PutMapping
    public Result<Void> edit(@RequestBody ChargingStationAdminSaveDTO saveDTO) {
        DistChargingStation station = new DistChargingStation();
        BeanUtils.copyProperties(saveDTO, station);
        station.setOperatorType(resolveEnum(ChargingOperatorType.class, saveDTO.getOperatorType(), "运营类型不合法"));
        chargingStationService.editStation(station);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('dist:charging:remove')")
    @DeleteMapping("/{ids}")
    public Result<Void> remove(@PathVariable Long[] ids) {
        chargingStationService.removeStation(ids);
        return Result.success();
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
