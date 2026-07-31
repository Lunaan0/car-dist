package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.vo.ChargingPileRealtimeVO;
import com.ruoyi.backend.mapper.DistChargingPileMapper;
import com.ruoyi.backend.mapper.DistChargingPileRealtimeMapper;
import com.ruoyi.backend.service.IDistChargingPileRealtimeService;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 充电桩实时状态数据服务实现。
 *
 * <p>实时数据按桩 ID 一对一存储。保存时先校验充电桩存在性，再按 pileId 查询，
 * 存在则更新字段并刷新 updateTime，不存在则新增记录。</p>
 */
@Service
@RequiredArgsConstructor
public class DistChargingPileRealtimeServiceImpl
        extends ServiceImpl<DistChargingPileRealtimeMapper, DistChargingPileRealtime>
        implements IDistChargingPileRealtimeService {

    private final DistChargingPileRealtimeMapper realtimeMapper;
    private final DistChargingPileMapper pileMapper;

    @Override
    public DistChargingPileRealtime getByPileId(Long pileId) {
        if (pileId == null) {
            throw new ServiceException("充电桩ID不能为空");
        }
        return realtimeMapper.selectByPileId(pileId);
    }

    @Override
    public DistChargingPileRealtime getRealtimeOrDefault(Long pileId) {
        if (pileId == null) {
            throw new ServiceException("充电桩ID不能为空");
        }
        // 优先获取实时数据
        DistChargingPileRealtime realtime = realtimeMapper.selectByPileId(pileId);
        if (realtime != null) {
            return realtime;
        }
        // 无实时数据时，从充电桩表取额定参数作为默认值
        DistChargingPile pile = pileMapper.selectById(pileId);
        if (pile == null) {
            throw new ServiceException("充电桩不存在");
        }
        return buildDefaultRealtime(pile);
    }

    @Override
    public ChargingPileRealtimeVO getRealtimeView(Long pileId) {
        ChargingPileRealtimeVO vo = new ChargingPileRealtimeVO();
        BeanUtils.copyProperties(getRealtimeOrDefault(pileId), vo);
        return vo;
    }

    /**
     * 从充电桩静态数据构造默认实时数据。
     *
     * <p>回退策略：
     * <ul>
     *   <li>电压 → voltageMax（最大输出电压）</li>
     *   <li>电流 → currentMax（最大输出电流）</li>
     *   <li>功率 → powerKw（额定功率）</li>
     *   <li>接口温度、累计运行天数 → null</li>
     * </ul>
     * </p>
     *
     * @param pile 充电桩实体
     * @return 默认实时数据对象
     */
    private DistChargingPileRealtime buildDefaultRealtime(DistChargingPile pile) {
        DistChargingPileRealtime defaultRealtime = new DistChargingPileRealtime();
        defaultRealtime.setPileId(pile.getId());
        defaultRealtime.setVoltage(pile.getVoltageMax());
        defaultRealtime.setCurrentA(pile.getCurrentMax());
        defaultRealtime.setPowerKw(pile.getPowerKw());
        // interfaceTemp 和 runningDays 保持 null
        defaultRealtime.setUpdateTime(LocalDateTime.now());
        return defaultRealtime;
    }

    @Override
    public void saveOrUpdateRealtime(DistChargingPileRealtime realtime) {
        if (realtime.getPileId() == null) {
            throw new ServiceException("充电桩ID不能为空");
        }
        // 校验充电桩存在性，避免为不存在的桩产生孤立实时数据
        DistChargingPile pile = pileMapper.selectById(realtime.getPileId());
        if (pile == null) {
            throw new ServiceException("充电桩不存在，无法保存实时数据");
        }
        // 数值合理性校验：所有测量值必须为非负数
        validateRealtimeValues(realtime);
        DistChargingPileRealtime existing = realtimeMapper.selectByPileId(realtime.getPileId());
        realtime.setUpdateTime(LocalDateTime.now());
        if (existing != null) {
            // 存在则更新，使用已有记录的主键
            realtime.setId(existing.getId());
            updateById(realtime);
        } else {
            // 不存在则新增，清空前端可能传入的 id，避免主键冲突
            realtime.setId(null);
            save(realtime);
        }
    }

    /**
     * 校验实时数据各数值字段的合理性。
     *
     * <p>电压、电流、功率、温度、运行天数均不可为负数；
     * 电压、电流、功率为空时不做范围校验（允许仅更新部分字段）。</p>
     *
     * @param realtime 待校验的实时数据
     */
    private void validateRealtimeValues(DistChargingPileRealtime realtime) {
        validateNonNegative("当前电压", realtime.getVoltage());
        validateNonNegative("当前电流", realtime.getCurrentA());
        validateNonNegative("当前功率", realtime.getPowerKw());
        validateNonNegative("接口温度", realtime.getInterfaceTemp());
        if (realtime.getRunningDays() != null && realtime.getRunningDays() < 0) {
            throw new ServiceException("累计运行天数不能为负数");
        }
    }

    /**
     * 校验 BigDecimal 字段非负。
     *
     * @param fieldName 字段中文名（用于错误提示）
     * @param value     字段值，为 null 时跳过校验
     */
    private void validateNonNegative(String fieldName, BigDecimal value) {
        if (value != null && value.compareTo(BigDecimal.ZERO) < 0) {
            throw new ServiceException(fieldName + "不能为负数");
        }
    }
}
