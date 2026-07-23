package com.ruoyi.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.SalesmanMaterialQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialFilterVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialPageVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.enums.CommonPowerStatus;
import com.ruoyi.backend.service.IDistMaterialService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SalesmanMaterialServiceTest {

    @Test
    void shouldReturnMaterialCardFieldsAndOperationPermissionsThroughPublishedMaterialService() {
        IDistMaterialService materialService = mock(IDistMaterialService.class);
        IDistUserService userService = mock(IDistUserService.class);
        SalesmanMaterialService service = createService(materialService, userService, activeStore());
        when(userService.getById(8L)).thenReturn(activeSalesman());

        DistMaterial material = new DistMaterial();
        material.setId(100L);
        material.setTitle("理想L7上市海报");
        material.setMaterialType(MaterialType.POSTER);
        material.setTopicName("新品上市");
        material.setFeatureTags("智能,豪华SUV");
        material.setCoverUrl("materials/l7-cover.png");
        material.setAllowPreview(CommonPowerStatus.ENABLED);
        material.setAllowSave(CommonPowerStatus.DISABLED);
        material.setAllowShare(CommonPowerStatus.ENABLED);
        // 内部审核、上下架字段不能经由业务员 VO 泄露。
        material.setAuditRemark("内部审核意见");
        material.setOfflineReason("内部下架原因");
        Page<DistMaterial> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(material));
        when(materialService.listAppPage(any(DistMaterialPageDTO.class))).thenReturn(page);

        SalesmanMaterialQueryDTO query = new SalesmanMaterialQueryDTO();
        query.setMaterialType("poster");
        query.setFeatureTag("豪华SUV");
        SalesmanMaterialPageVO result = service.listForSalesman(8L, query);

        assertEquals(1, result.getRecords().size());
        assertEquals("理想L7上市海报", result.getRecords().get(0).getTitle());
        assertEquals("poster", result.getRecords().get(0).getMaterialType());
        assertEquals(1, result.getRecords().get(0).getAllowPreview());
        assertEquals(0, result.getRecords().get(0).getAllowSave());
        assertEquals(1, result.getRecords().get(0).getAllowShare());
        verify(materialService).listAppPage(any(DistMaterialPageDTO.class));

        when(materialService.getAppDetail(100L)).thenReturn(material);
        var detail = service.getDetailForSalesman(8L, 100L);
        assertEquals(1, detail.getAllowPreview());
        assertEquals(0, detail.getAllowSave());
        assertEquals(1, detail.getAllowShare());
    }

    @Test
    void shouldRejectNonSalesmanBeforeQueryingMaterials() {
        IDistMaterialService materialService = mock(IDistMaterialService.class);
        IDistUserService userService = mock(IDistUserService.class);
        SalesmanMaterialService service = createService(materialService, userService, activeStore());

        DistUser owner = new DistUser();
        owner.setId(9L);
        owner.setStoreId(1L);
        owner.setRoleType(DistUserRoleType.OWNER);
        when(userService.getById(9L)).thenReturn(owner);

        assertThrows(ServiceException.class, () -> service.listForSalesman(9L, new SalesmanMaterialQueryDTO()));
        verify(materialService, never()).listAppPage(any(DistMaterialPageDTO.class));
    }

    @Test
    void shouldNotExposeRetiredPosterGenerationPermission() throws Exception {
        DistMaterial material = new DistMaterial();
        material.setAllowGenerate(CommonPowerStatus.ENABLED);

        String json = new ObjectMapper().writeValueAsString(material);

        assertFalse(json.contains("\"allowGenerate\""));
    }

    @Test
    void shouldRejectInvalidMaterialTypeBeforeQueryingMaterials() {
        IDistMaterialService materialService = mock(IDistMaterialService.class);
        IDistUserService userService = mock(IDistUserService.class);
        SalesmanMaterialService service = createService(materialService, userService, activeStore());
        when(userService.getById(8L)).thenReturn(activeSalesman());

        SalesmanMaterialQueryDTO query = new SalesmanMaterialQueryDTO();
        query.setMaterialType("unknown");

        assertThrows(ServiceException.class, () -> service.listForSalesman(8L, query));
        verify(materialService, never()).listAppPage(any(DistMaterialPageDTO.class));
    }

    @Test
    void shouldBuildFiltersFromOnlyVisibleMaterials() {
        IDistMaterialService materialService = mock(IDistMaterialService.class);
        IDistUserService userService = mock(IDistUserService.class);
        SalesmanMaterialService service = createService(materialService, userService, activeStore());
        when(userService.getById(8L)).thenReturn(activeSalesman());

        DistMaterial first = new DistMaterial();
        first.setTopicName("新品上市");
        first.setFeatureTags("智能,豪华SUV");
        DistMaterial second = new DistMaterial();
        second.setTopicName("门店活动");
        second.setFeatureTags("智能,试驾");
        when(materialService.listAppFilterSource(any(DistMaterialPageDTO.class))).thenReturn(List.of(first, second));

        SalesmanMaterialFilterVO result = service.listFiltersForSalesman(8L, "poster");

        assertEquals(List.of("新品上市", "门店活动"), result.getTopicNames());
        assertEquals(List.of("智能", "豪华SUV", "试驾"), result.getFeatureTags());
        verify(materialService).listAppFilterSource(any(DistMaterialPageDTO.class));
    }

    @Test
    void shouldRejectSalesmanWhoseStoreIsDisabled() {
        IDistMaterialService materialService = mock(IDistMaterialService.class);
        IDistUserService userService = mock(IDistUserService.class);
        DistStore disabledStore = activeStore();
        disabledStore.setStatus("1");
        SalesmanMaterialService service = createService(materialService, userService, disabledStore);
        when(userService.getById(8L)).thenReturn(activeSalesman());

        assertThrows(ServiceException.class, () -> service.listForSalesman(8L, new SalesmanMaterialQueryDTO()));
        verify(materialService, never()).listAppPage(any(DistMaterialPageDTO.class));
    }

    private static SalesmanMaterialService createService(IDistMaterialService materialService,
                                                              IDistUserService userService,
                                                              DistStore store) {
        IDistStoreService storeService = mock(IDistStoreService.class);
        when(storeService.getById(1L)).thenReturn(store);
        return new SalesmanMaterialService(materialService, userService, storeService);
    }

    private static DistUser activeSalesman() {
        DistUser salesman = new DistUser();
        salesman.setId(8L);
        salesman.setStoreId(1L);
        salesman.setRoleType(DistUserRoleType.SALESMAN);
        salesman.setStatus(false);
        return salesman;
    }

    private static DistStore activeStore() {
        DistStore store = new DistStore();
        store.setId(1L);
        store.setStatus("0");
        return store;
    }
}
