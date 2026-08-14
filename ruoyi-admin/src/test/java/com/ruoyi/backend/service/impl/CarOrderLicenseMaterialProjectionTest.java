package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.domain.CarOrderLicenseMaterial;
import com.ruoyi.backend.entity.vo.CarOrderLicenseMaterialVO;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CarOrderLicenseMaterialProjectionTest {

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
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "license-projection-test"),
            CarOrderLicense.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "license-material-projection-test"),
            CarOrderLicenseMaterial.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldIncludeCustomerSelectionVoucherWithStaffMaterials() {
        authenticateAdmin();
        LocalDateTime submittedTime = LocalDateTime.of(2026, 8, 4, 14, 0);
        CarOrderLicense license = ownerSelectionLicense("PENDING", null);
        license.setOwnerSelectionSubmittedTime(submittedTime);
        when(licenseMapper.selectById(88L)).thenReturn(license);

        CarOrderLicenseMaterial staffMaterial = new CarOrderLicenseMaterial();
        staffMaterial.setId(9L);
        staffMaterial.setMaterialType("IDENTITY_PROOF");
        staffMaterial.setFileName("identity.png");
        staffMaterial.setObjectKey("license/88/material/identity.png");
        staffMaterial.setReviewStatus("APPROVED");
        when(materialMapper.selectList(any())).thenReturn(List.of(staffMaterial));

        List<CarOrderLicenseMaterialVO> result = service.listMaterials(88L);

        assertEquals(2, result.size());
        CarOrderLicenseMaterialVO customerMaterial = result.get(0);
        assertNull(customerMaterial.getId());
        assertEquals("OWNER_SELECTION_VOUCHER", customerMaterial.getMaterialType());
        assertEquals("CUSTOMER", customerMaterial.getMaterialSource());
        assertEquals("OWNER_SELECTION", customerMaterial.getReviewTarget());
        assertEquals("客户选号凭证.png", customerMaterial.getFileName());
        assertEquals("PENDING", customerMaterial.getReviewStatus());
        assertEquals(submittedTime, customerMaterial.getCreateTime());
        assertEquals("STAFF", result.get(1).getMaterialSource());
        assertEquals("MATERIAL", result.get(1).getReviewTarget());
    }

    @Test
    void shouldExposeCustomerRejectionStatusAndReasonInMaterialList() {
        authenticateAdmin();
        CarOrderLicense license = ownerSelectionLicense("REJECTED", "截图中的车牌号不清晰");
        when(licenseMapper.selectById(88L)).thenReturn(license);
        when(materialMapper.selectList(any())).thenReturn(Collections.emptyList());

        CarOrderLicenseMaterialVO customerMaterial = service.listMaterials(88L).get(0);

        assertEquals("REJECTED", customerMaterial.getReviewStatus());
        assertEquals("截图中的车牌号不清晰", customerMaterial.getReviewRemark());
        assertEquals("license/88/owner-selection/2026/08/04/new-voucher.png", customerMaterial.getObjectKey());
    }

    private CarOrderLicense ownerSelectionLicense(String reviewStatus, String reviewRemark) {
        CarOrderLicense license = new CarOrderLicense();
        license.setId(88L);
        license.setOwnerHandlingMode("SELF");
        license.setOwnerSubmittedPlateNo("赣A12345");
        license.setOwnerSelectionVoucherObjectKey(
            "license/88/owner-selection/2026/08/04/new-voucher.png");
        license.setOwnerSelectionReviewStatus(reviewStatus);
        license.setOwnerSelectionReviewRemark(reviewRemark);
        return license;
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
