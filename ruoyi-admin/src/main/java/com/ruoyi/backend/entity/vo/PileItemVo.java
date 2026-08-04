package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.ChargingInterfaceType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 桩列表单项 VO
 */
@Data
public class PileItemVo {

    /**
     * 构造 App 充电站详情中的充电桩视图。
     *
     * <p>公共视图不返回 OCPP 设备标识；该标识属于运营配置，不应随 App 站点详情下发。</p>
     */
    public static PileItemVo fromPublicView(DistChargingPile pile) {
        return from(pile, false);
    }

    /** 构造管理端充电桩视图，保留 OCPP 设备标识用于设备配置和故障排查。 */
    public static PileItemVo fromManagementView(DistChargingPile pile) {
        return from(pile, true);
    }

    private static PileItemVo from(DistChargingPile pile, boolean includeOcppChargePointId) {
        PileItemVo item = new PileItemVo();
        item.setPileId(pile.getId());
        item.setStationId(pile.getStationId());
        item.setPileNo(pile.getPileNo());
        item.setOcppChargePointId(includeOcppChargePointId ? pile.getOcppChargePointId() : null);
        item.setPileName(pile.getPileName());
        item.setChargeType(pile.getChargeType() == null ? null : pile.getChargeType().getCode());
        item.setCurrentType(pile.getCurrentType() == null ? null : pile.getCurrentType().getCode());
        item.setInterfaceTypeCode(pile.getInterfaceType() == null ? null : pile.getInterfaceType().getCode());
        item.setChargeTypeText(pile.getChargeType());
        item.setCurrentTypeText(pile.getCurrentType());
        item.setInterfaceType(pile.getInterfaceType());
        item.setPowerKw(pile.getPowerKw());
        item.setVoltageMin(pile.getVoltageMin());
        item.setVoltageMax(pile.getVoltageMax());
        item.setCurrentMax(pile.getCurrentMax());
        item.setSortOrder(pile.getSortOrder());
        if (pile.getStatus() != null) {
            item.setStatus(pile.getStatus().getCode());
            item.setStatusText(pile.getStatus().getMessage());
            item.setStatusColor(resolveStatusColor(pile.getStatus()));
        }
        return item;
    }

    private static String resolveStatusColor(PileStatus status) {
        return switch (status) {
            case AVAILABLE -> "green";
            case OCCUPIED -> "orange";
            case FAULT -> "red";
            case MAINTENANCE -> "gray";
        };
    }

    /** 充电桩ID */
    private Long pileId;

    private Long stationId;

    /** 桩编号，如：01号桩 */
    private String pileNo;

    /** OCPP 协议设备标识，仅供运营端配置和排查使用。 */
    private String ocppChargePointId;

    /** 桩名称，如：01号桩 */
    private String pileName;

    /** 电流类型：0直流 1交流 */
    private Integer currentType;
    private Integer chargeType;
    private Integer interfaceTypeCode;
    private ChargeType chargeTypeText;

    /** 电流类型文案，如：国标直流 */
    private CurrentType currentTypeText;
    private ChargingInterfaceType interfaceType;

    /** 功率（kW），如：120 */
    private BigDecimal powerKw;
    private BigDecimal voltageMin;
    private BigDecimal voltageMax;
    private BigDecimal currentMax;
    private Integer sortOrder;

    /** 状态：0可用 1占用中 2故障 3维修中 */
    private Integer status;

    /** 状态文案：可用/占用/故障/维修中 */
    private String statusText;

    /** 状态颜色：green/orange/red/gray（前端可直接用） */
    private String statusColor;
}
