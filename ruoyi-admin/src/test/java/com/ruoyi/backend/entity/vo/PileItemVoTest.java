package com.ruoyi.backend.entity.vo;

import com.ruoyi.backend.entity.domain.DistChargingPile;
import com.ruoyi.backend.enums.ChargeType;
import com.ruoyi.backend.enums.CurrentType;
import com.ruoyi.backend.enums.PileStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PileItemVoTest {

    @Test
    void shouldKeepPublicAndManagementFieldBoundaries() {
        DistChargingPile pile = new DistChargingPile();
        pile.setId(1L);
        pile.setStationId(2L);
        pile.setPileNo("01");
        pile.setPileName("01号桩");
        pile.setOcppChargePointId("CP-001");
        pile.setChargeType(ChargeType.FAST);
        pile.setCurrentType(CurrentType.DC);
        pile.setStatus(PileStatus.AVAILABLE);

        PileItemVo publicView = PileItemVo.fromPublicView(pile);
        PileItemVo managementView = PileItemVo.fromManagementView(pile);

        assertAll(
            () -> assertNull(publicView.getOcppChargePointId()),
            () -> assertEquals("CP-001", managementView.getOcppChargePointId()),
            () -> assertEquals(pile.getChargeType().getCode(), publicView.getChargeType()),
            () -> assertEquals(pile.getCurrentType().getCode(), publicView.getCurrentType()),
            () -> assertEquals(PileStatus.AVAILABLE.getCode(), publicView.getStatus()),
            () -> assertEquals("green", publicView.getStatusColor())
        );
    }
}
