package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ruoyi.backend.entity.domain.CarOrder;
import com.ruoyi.backend.entity.domain.CarOrderLicense;
import com.ruoyi.backend.entity.vo.OwnerLicenseApplicationVO;
import com.ruoyi.backend.mapper.CarOrderLicenseEventMapper;
import com.ruoyi.backend.mapper.CarOrderLicenseMapper;
import com.ruoyi.backend.mapper.DistOrderMapper;
import com.ruoyi.common.exception.ServiceException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OwnerLicenseApplicationServiceTest {

    private DistOrderMapper orderMapper;
    private CarOrderLicenseMapper licenseMapper;
    private CarOrderLicenseEventMapper eventMapper;
    private OrderDepartmentTaskService departmentTaskService;
    private OwnerLicenseApplicationService service;
    private CarOrderLicense license;

    @BeforeAll
    static void initializeMybatisMetadata() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "owner-license-test"), CarOrderLicense.class);
    }

    @BeforeEach
    void setUp() {
        orderMapper = mock(DistOrderMapper.class);
        licenseMapper = mock(CarOrderLicenseMapper.class);
        eventMapper = mock(CarOrderLicenseEventMapper.class);
        departmentTaskService = mock(OrderDepartmentTaskService.class);
        service = new OwnerLicenseApplicationService(orderMapper, licenseMapper, eventMapper, departmentTaskService);

        CarOrder order = new CarOrder();
        order.setId(100L);
        order.setCustomerUserId(7L);
        order.setOrderType("new_car");
        when(orderMapper.selectById(100L)).thenReturn(order);

        license = new CarOrderLicense();
        license.setId(20L);
        license.setOrderId(100L);
        license.setLicenseStatus("FORMAL_DOC_PENDING");
        when(licenseMapper.selectOne(any(Wrapper.class))).thenReturn(license);
    }

    @Test
    void shouldOnlyAllowArchiveMaterialUploadAfterOwnerDeliveryConfirmation() {
        license.setLicenseStatus("TEMP_PLATE_COMPLETED");

        ServiceException exception = assertThrows(ServiceException.class, () ->
            service.validateArchiveMaterialUpload(7L, 100L,
                OwnerLicenseApplicationService.ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE, null));

        assertTrue(exception.getMessage().contains("确认交车后"));
    }

    @Test
    void shouldRequireDrivingLicenseNumber() {
        ServiceException exception = assertThrows(ServiceException.class, () ->
            service.validateArchiveMaterialUpload(7L, 100L,
                OwnerLicenseApplicationService.ARCHIVE_MATERIAL_DRIVING_LICENSE, " "));

        assertTrue(exception.getMessage().contains("行驶证编号不能为空"));
    }

    @Test
    void shouldRejectObjectOutsideCurrentLicenseArchiveFolder() {
        ServiceException exception = assertThrows(ServiceException.class, () ->
            service.registerArchiveMaterial(7L, 100L,
                OwnerLicenseApplicationService.ARCHIVE_MATERIAL_REGISTRATION_ARCHIVE,
                null, "license/99/archive/file.jpg"));

        assertTrue(exception.getMessage().contains("当前牌证工单"));
    }

    @Test
    void shouldRegisterOwnerDrivingLicenseAsPendingArchiveMaterial() {
        when(licenseMapper.update(isNull(), any())).thenReturn(1);

        OwnerLicenseApplicationVO result = service.registerArchiveMaterial(7L, 100L,
            OwnerLicenseApplicationService.ARCHIVE_MATERIAL_DRIVING_LICENSE,
            "DL-2026-001", "license/20/archive/driving.jpg");

        assertEquals("DL-2026-001", result.getDrivingLicenseNo());
        assertEquals(Boolean.TRUE, result.getDrivingLicenseUploaded());
        assertEquals(Boolean.FALSE, result.getRegistrationArchiveUploaded());
        assertEquals("FORMAL_DOC_PENDING", result.getLicenseStatus());
    }

    @Test
    void shouldRejectLicenseAccessForNonNewCarOrder() {
        CarOrder accessoryOrder = new CarOrder();
        accessoryOrder.setId(101L);
        accessoryOrder.setCustomerUserId(7L);
        accessoryOrder.setOrderType("accessory");
        when(orderMapper.selectById(101L)).thenReturn(accessoryOrder);

        ServiceException exception = assertThrows(ServiceException.class,
            () -> service.get(7L, 101L));

        assertEquals("当前订单不是新车购车订单，不能办理牌证", exception.getMessage());
    }
}
