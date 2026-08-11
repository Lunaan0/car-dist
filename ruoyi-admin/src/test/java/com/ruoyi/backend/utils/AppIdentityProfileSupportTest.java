package com.ruoyi.backend.utils;

import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.vo.AppUserProfileVO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;

class AppIdentityProfileSupportTest {

    @Test
    void shouldShowMrForAnOddIdentityGenderSequence() {
        DistUser user = new DistUser();
        user.setRealName("张三");
        user.setIdCardNo("110105194912310038");

        AppUserProfileVO profile = AppIdentityProfileSupport.buildProfile(user);

        assertTrue(profile.getIdentityBound());
        assertEquals("张**先生", profile.getDisplayName());
        assertEquals("张**", profile.getRealName());
        assertEquals("110105********0038", profile.getMaskedIdCardNo());
    }

    @Test
    void shouldShowMsForAnEvenIdentityGenderSequence() {
        DistUser user = new DistUser();
        user.setRealName("李四");
        user.setIdCardNo("11010519491231002X");

        assertEquals("李**女士", AppIdentityProfileSupport.buildProfile(user).getDisplayName());
    }

    @Test
    void shouldUseFixedFallbackWhenIdentityIsMissingOrInvalid() {
        DistUser user = new DistUser();
        user.setRealName("张三");

        assertFalse(AppIdentityProfileSupport.buildProfile(user).getIdentityBound());
        assertEquals("李**", AppIdentityProfileSupport.buildProfile(user).getDisplayName());
        assertFalse(AppIdentityProfileSupport.isValidIdCardNo("110105194912310039"));
    }

    @Test
    void shouldMaskEmailAndReturnRegistrationTime() {
        DistUser user = new DistUser();
        user.setId(10086L);
        user.setIsStoreEmployee(true);
        user.setEmail("liuwenlong@example.com");
        user.setCreateTime(new Date(0));

        AppUserProfileVO profile = AppIdentityProfileSupport.buildProfile(user);

        assertEquals(10086L, profile.getId());
        assertTrue(profile.getStoreEmployee());
        assertEquals("l***@example.com", profile.getMaskedEmail());
        assertEquals("1970-01-01 08:00:00", profile.getRegisteredAt());
    }
}
