package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.entity.dto.ChargingPileAdminSaveDTO;
import com.ruoyi.backend.entity.vo.ChargingConfirmVo;
import com.ruoyi.backend.entity.vo.PileItemVo;

import java.util.List;

/**
 * 充电桩设备管理服务。
 *
 * <p>充电桩从属于充电站，设备状态影响 App 可下单性。新增、编辑和删除后应由实现同步所属站点统计，
 * 调用方不能仅依赖站点缓存的空闲桩数量作最终下单判断。</p>
 */
public interface IDistChargingPileService extends IService<DistChargingPile> {

    /** @param stationId 充电站主键 @return 该站点下的充电桩列表 */
    List<PileItemVo> listByStationId(Long stationId);

    /** @param pile 待新增的充电桩 */
    void addPile(DistChargingPile pile);

    void addPile(ChargingPileAdminSaveDTO saveDTO);

    /** @param pile 含主键的待修改充电桩 */
    void editPile(DistChargingPile pile);

    void editPile(ChargingPileAdminSaveDTO saveDTO);

    /** @param ids 待删除充电桩主键数组 */
    void removePile(Long[] ids);

    /** @param id 充电桩主键 @return 充电桩详情 */
    PileItemVo getInfoById(Long id);

    /** @param pileId 充电桩主键 @return 下单确认所需的设备、站点及费用信息 */
    ChargingConfirmVo getConfirmInfo(Long pileId);
}
