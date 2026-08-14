package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrderInfo;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarOrderLicenseEvent;
import com.ruoyi.backend.entity.dto.CarOrderLicenseArchiveDTO;
import com.ruoyi.backend.entity.dto.CarOrderLicenseSelectionDTO;
import com.ruoyi.backend.mapper.CarOrderFlowLogMapper;
import com.ruoyi.backend.mapper.CarOrderInfoMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMaterialMapper;
import com.ruoyi.backend.mapper.CarVehicleMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.backend.service.BusinessOutboxService;
import com.ruoyi.backend.service.PurchaseFeeFinalizationService;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.extend.service.ObjectStorageService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarOrderLicenseSelectionTest {

    @Mock private CarOrderLicenseMapper licenseMapper;
    @Mock private CarOrderLicenseMaterialMapper materialMapper;
    @Mock private CarOrderLicenseEventMapper eventMapper;
    @Mock private DistOrderMapper orderMapper;
    @Mock private CarOrderInfoMapper orderInfoMapper;
    @Mock private CarOrderFlowLogMapper flowLogMapper;
    @Mock private CarVehicleMapper carVehicleMapper;
    @Mock private ObjectStorageService objectStorageService;
    @Mock private PurchaseFeeFinalizationService purchaseFeeFinalizationService;
    @Mock private BusinessOutboxService outboxService;

    @InjectMocks private CarOrderLicenseServiceImpl service;

    @BeforeAll
    static void initializeMybatisMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "license-selection-test"),
            CarOrderLicense.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void dealerCanRegisterFinalPlateAfterEnteringProcessing() {
        authenticateAdmin();
        CarOrderLicense license = processingLicense("DEALER");
        when(licenseMapper.selectById(88L)).thenReturn(license);
        when(licenseMapper.selectOne(any())).thenReturn(null);
        when(licenseMapper.update(any(CarOrderLicense.class), any())).thenReturn(1);

        service.saveSelection(selection("赣A12345"));

        assertEquals("赣A12345", license.getPlateNo());
        assertEquals("门店现场随机选号", license.getSelectionMode());
        assertEquals("SELECTED", license.getLicenseStatus());
        verify(eventMapper).insert(any(CarOrderLicenseEvent.class));
    }

    @Test
    void missingHandlingModeCannotRegisterFinalPlate() {
        authenticateAdmin();
        when(licenseMapper.selectById(88L)).thenReturn(processingLicense(null));

        ServiceException error = assertThrows(ServiceException.class,
            () -> service.saveSelection(selection("赣A12345")));

        assertEquals("车主确认门店代办或自行选号后，才能登记最终车牌", error.getMessage());
    }

    @Test
    void selfSelectionStillRequiresApprovedOwnerResult() {
        authenticateAdmin();
        CarOrderLicense license = processingLicense("SELF");
        license.setOwnerSubmittedPlateNo("赣A12345");
        license.setOwnerSelectionReviewStatus("PENDING");
        when(licenseMapper.selectById(88L)).thenReturn(license);

        ServiceException error = assertThrows(ServiceException.class,
            () -> service.saveSelection(selection("赣A12345")));

        assertEquals("车主自主选号结果审核通过后才能登记最终车牌", error.getMessage());
    }

    @Test
    void archiveReusesActualFeesAlreadySavedOnOrder() {
        authenticateAdmin();
        CarOrderLicense license = selectedLicense();
        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(101L);
        info.setConfirmedPurchaseTaxCents(100_000L);
        info.setConfirmedLicenseFeeCents(100_000L);
        when(licenseMapper.selectById(88L)).thenReturn(license);
        when(orderInfoMapper.selectById(101L)).thenReturn(info);
        when(licenseMapper.update(any(CarOrderLicense.class), any())).thenReturn(1);

        service.archive(archiveRequest());

        assertEquals("ARCHIVED", license.getLicenseStatus());
        verify(purchaseFeeFinalizationService, never()).recordActualFees(any());
        verify(eventMapper).insert(any(CarOrderLicenseEvent.class));
    }

    @Test
    void archiveExplainsWhenSavedPurchaseTaxIsMissing() {
        authenticateAdmin();
        CarOrderInfo info = new CarOrderInfo();
        info.setOrderId(101L);
        info.setConfirmedLicenseFeeCents(100_000L);
        when(licenseMapper.selectById(88L)).thenReturn(selectedLicense());
        when(orderInfoMapper.selectById(101L)).thenReturn(info);

        ServiceException error = assertThrows(ServiceException.class,
            () -> service.archive(archiveRequest()));

        assertEquals("请先登记购置税实际金额", error.getMessage());
    }

    private CarOrderLicense processingLicense(String handlingMode) {
        CarOrderLicense license = new CarOrderLicense();
        license.setId(88L);
        license.setLicenseStatus("PROCESSING");
        license.setOwnerHandlingMode(handlingMode);
        return license;
    }

    private CarOrderLicense selectedLicense() {
        CarOrderLicense license = new CarOrderLicense();
        license.setId(88L);
        license.setOrderId(101L);
        license.setLicenseStatus("SELECTED");
        return license;
    }

    private CarOrderLicenseArchiveDTO archiveRequest() {
        CarOrderLicenseArchiveDTO dto = new CarOrderLicenseArchiveDTO();
        dto.setLicenseId(88L);
        dto.setDrivingLicenseNo("DL-20260805");
        dto.setDrivingLicenseObjectKey("license/88/archive/driving-license.jpg");
        dto.setRegistrationArchiveObjectKey("license/88/archive/registration.zip");
        return dto;
    }

    private CarOrderLicenseSelectionDTO selection(String plateNo) {
        CarOrderLicenseSelectionDTO dto = new CarOrderLicenseSelectionDTO();
        dto.setLicenseId(88L);
        dto.setPlateNo(plateNo);
        dto.setSelectionMode("门店现场随机选号");
        dto.setSelectionTime(LocalDateTime.of(2026, 8, 5, 10, 0));
        return dto;
    }

    private void authenticateAdmin() {
        SysUser user = new SysUser();
        user.setUserId(1L);
        user.setUserName("license-auditor");
        LoginUser loginUser = new LoginUser(1L, 1L, user, Collections.emptySet());
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(loginUser, null));
    }
}
