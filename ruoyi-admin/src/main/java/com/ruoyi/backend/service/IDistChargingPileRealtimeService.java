package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistChargingPileRealtime;
import com.ruoyi.backend.entity.vo.ChargingPileRealtimeVO;

/**
 * 充电桩实时状态数据服务。
 *
 * <p>实时数据按桩 ID 一对一存储，不存在时自动新增，存在时更新。</p>
 */
public interface IDistChargingPileRealtimeService extends IService<DistChargingPileRealtime> {

    /** @param pileId 充电桩主键 @return 该桩的实时数据，不存在返回 null */
    DistChargingPileRealtime getByPileId(Long pileId);

    /**
     * 获取充电桩实时数据，无记录时从充电桩表取额定参数作为默认值。
     *
     * <p>回退策略：
     * <ul>
     *   <li>电压 → 充电桩表的 voltageMax（最大输出电压）</li>
     *   <li>电流 → 充电桩表的 currentMax（最大输出电流）</li>
     *   <li>功率 → 充电桩表的 powerKw（额定功率）</li>
     *   <li>接口温度、累计运行天数 → 保持 null</li>
     * </ul>
     * </p>
     *
     * @param pileId 充电桩主键
     * @return 实时数据或默认数据，不会返回 null
     */
    DistChargingPileRealtime getRealtimeOrDefault(Long pileId);

    /** @return 管理端允许展示的实时字段，不包含实时表内部主键 */
    ChargingPileRealtimeVO getRealtimeView(Long pileId);

    /**
     * 保存或更新充电桩实时数据。
     *
     * <p>根据 pileId 查找已有记录，存在则更新，不存在则新增。</p>
     *
     * @param realtime 实时数据（pileId 必填）
     */
    void saveOrUpdateRealtime(DistChargingPileRealtime realtime);
}
