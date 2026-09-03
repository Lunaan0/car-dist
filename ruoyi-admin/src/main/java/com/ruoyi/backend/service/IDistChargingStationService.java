package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistChargingStation;
import com.ruoyi.backend.entity.dto.ChargingStationAdminPageDTO;
import com.ruoyi.backend.entity.dto.ChargingStationAdminSaveDTO;
import com.ruoyi.backend.entity.dto.ChargingStationPageDTO;
import com.ruoyi.backend.entity.vo.ChargingAllStatsVo;
import com.ruoyi.backend.entity.vo.ChargingStationDetailVo;
import com.ruoyi.backend.entity.vo.ChargingStationAdminVo;
import com.ruoyi.backend.entity.vo.ChargingStationVo;

/**
 * 充电站主数据与站点统计服务。
 *
 * <p>App 查询与后台维护使用不同入口。站点可用桩数、使用中桩数等为设备状态聚合结果，
 * 修改充电桩或订单状态后必须刷新对应站点统计。</p>
 *
 * @author author
 * @since 2026-07-01
 */
public interface IDistChargingStationService extends IService<DistChargingStation> {

    /** @return 全部充电站的聚合运营统计 */
    ChargingAllStatsVo allInfo();

    /** @param pageDTO App 查询条件 @return 面向 App 的站点分页数据 */
    IPage<ChargingStationVo> listPage(ChargingStationPageDTO pageDTO);

    /** @param pageDTO 后台查询条件 @return 管理端站点分页数据 */
    IPage<ChargingStationAdminVo> listAdminPage(ChargingStationAdminPageDTO pageDTO);

    ChargingStationVo getVoById(Long id);

    ChargingStationAdminVo getAdminInfoById(Long id);

    void addStation(DistChargingStation station);

    void addStation(ChargingStationAdminSaveDTO saveDTO);

    void editStation(DistChargingStation station);

    void editStation(ChargingStationAdminSaveDTO saveDTO);

    void removeStation(Long[] ids);

    ChargingStationDetailVo getStationDetail(Long id);

    /**
     * 重算指定站点的充电桩聚合状态。
     *
     * @param stationId 充电站主键
     */
    void refreshPileStats(Long stationId);
}
