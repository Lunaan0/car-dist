package com.ruoyi.common.utils;

import com.ruoyi.common.utils.ip.IpUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CommonUtilityConsolidationTest {

    @Test
    void publicIpShouldPreferExplicitAddressAndTrimWhitespace() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.20");

        assertEquals("8.8.8.8", IpUtils.getPublicIpAddr(" 8.8.8.8 ", request));
    }

    @Test
    void publicIpShouldUseRequestAddressAndRejectInternalAddress() {
        MockHttpServletRequest publicRequest = new MockHttpServletRequest();
        publicRequest.setRemoteAddr("1.2.3.4");
        MockHttpServletRequest internalRequest = new MockHttpServletRequest();
        internalRequest.setRemoteAddr("192.168.1.20");

        assertEquals("1.2.3.4", IpUtils.getPublicIpAddr(publicRequest));
        assertNull(IpUtils.getPublicIpAddr(internalRequest));
    }

    @Test
    void addressOutside172PrivateRangeShouldRemainPublic() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.168.1.20");

        assertEquals("172.168.1.20", IpUtils.getPublicIpAddr(request));
    }

    @Test
    void localDateTimeConversionShouldKeepNullAndSystemTimeZoneSemantics() {
        LocalDateTime time = LocalDateTime.of(2026, 8, 1, 12, 30, 45);

        assertNull(DateUtils.toDate((LocalDateTime) null));
        assertEquals(Date.from(time.atZone(ZoneId.systemDefault()).toInstant()), DateUtils.toDate(time));
    }
}
