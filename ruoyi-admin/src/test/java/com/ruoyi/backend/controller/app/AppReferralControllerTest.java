package com.ruoyi.backend.controller.app;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.vo.AppReferralIncomeVO;
import com.ruoyi.backend.service.IDeliveryRuleConfigService;
import com.ruoyi.backend.service.IDistReferralRewardService;
import com.ruoyi.backend.service.ReferralRelationshipService;
import com.ruoyi.backend.utils.AppSecurityUtils;
import com.ruoyi.common.core.domain.AjaxResult;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppReferralControllerTest {

    @Test
    void shouldPageOnlyCurrentUsersReferralRecords() {
        IDistReferralRewardService rewardService = mock(IDistReferralRewardService.class);
        IDeliveryRuleConfigService ruleConfigService = mock(IDeliveryRuleConfigService.class);
        AppReferralController controller = new AppReferralController(
            rewardService, ruleConfigService, null, mock(ReferralRelationshipService.class));
        Page<AppReferralIncomeVO.ReferralRecordVO> page = new Page<>(2, 20, 37);
        when(rewardService.listReferralRecords(8L, 2, 20, "completed", "客户")).thenReturn(page);

        try (MockedStatic<AppSecurityUtils> security = mockStatic(AppSecurityUtils.class)) {
            security.when(AppSecurityUtils::getRequiredDistUserId).thenReturn(8L);

            AjaxResult result = controller.getRecords(2, 20, "completed", "客户");

            assertSame(page, result.get(AjaxResult.DATA_TAG));
            verify(rewardService).listReferralRecords(8L, 2, 20, "completed", "客户");
        }
    }
}
