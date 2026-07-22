package com.ruoyi.backend.service;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ruoyi.backend.entity.domain.DistMaterial;
import com.ruoyi.backend.entity.domain.DistStore;
import com.ruoyi.backend.entity.domain.DistUser;
import com.ruoyi.backend.entity.dto.DistMaterialPageDTO;
import com.ruoyi.backend.entity.dto.SalesmanMaterialQueryDTO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialDetailVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialFilterVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialListVO;
import com.ruoyi.backend.entity.vo.SalesmanMaterialPageVO;
import com.ruoyi.backend.enums.DistUserRoleType;
import com.ruoyi.backend.enums.MaterialType;
import com.ruoyi.backend.service.IDistMaterialService;
import com.ruoyi.backend.service.IDistStoreService;
import com.ruoyi.backend.service.IDistUserService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 业务员素材库仅作为总部统一素材的受控读取入口。
 *
 * <p>上架状态、审核状态和发布有效期均由 {@link IDistMaterialService} 统一校验，不能在此处复制一份容易漂移的条件。
 * 素材当前没有门店维度，但仍需验证调用者是启用且绑定门店的业务员，避免普通车主直接访问业务员端地址。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanMaterialService {

    private final IDistMaterialService distMaterialService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    public SalesmanMaterialPageVO listForSalesman(Long salesmanId, SalesmanMaterialQueryDTO queryDTO) {
        requireActiveSalesman(salesmanId);
        IPage<DistMaterial> page = distMaterialService.listAppPage(toPageQuery(queryDTO));

        SalesmanMaterialPageVO result = new SalesmanMaterialPageVO();
        result.setTotal(page.getTotal());
        result.setPages(page.getPages());
        result.setCurrent(page.getCurrent());
        result.setSize(page.getSize());
        result.setRecords(page.getRecords().stream().map(this::toListVO).toList());
        return result;
    }

    public SalesmanMaterialDetailVO getDetailForSalesman(Long salesmanId, Long materialId) {
        requireActiveSalesman(salesmanId);
        DistMaterial material = distMaterialService.getAppDetail(materialId);
        if (material == null) {
            throw new ServiceException("素材不存在或当前不可用");
        }
        return toDetailVO(material);
    }

    public SalesmanMaterialFilterVO listFiltersForSalesman(Long salesmanId, String materialType) {
        requireActiveSalesman(salesmanId);
        validateMaterialType(materialType);

        // 复用 App 可见性查询，避免将草稿、驳回或已下架素材中的专题/特质泄露给业务员端。
        DistMaterialPageDTO query = new DistMaterialPageDTO();
        query.setMaterialType(materialType);
        List<DistMaterial> materials = distMaterialService.listAppFilterSource(query);

        Set<String> topicNames = new LinkedHashSet<>();
        Set<String> featureTags = new LinkedHashSet<>();
        for (DistMaterial material : materials) {
            addIfPresent(topicNames, material.getTopicName());
            // 数据库存的是逗号分隔标签；拆分仅用于构造筛选项，素材列表和详情仍返回原始 featureTags 字段。
            if (StringUtils.isNotEmpty(material.getFeatureTags())) {
                for (String featureTag : material.getFeatureTags().split(",")) {
                    addIfPresent(featureTags, featureTag);
                }
            }
        }
        SalesmanMaterialFilterVO result = new SalesmanMaterialFilterVO();
        result.setTopicNames(new ArrayList<>(topicNames));
        result.setFeatureTags(new ArrayList<>(featureTags));
        return result;
    }

    private DistMaterialPageDTO toPageQuery(SalesmanMaterialQueryDTO queryDTO) {
        SalesmanMaterialQueryDTO query = queryDTO == null ? new SalesmanMaterialQueryDTO() : queryDTO;
        validateMaterialType(query.getMaterialType());
        DistMaterialPageDTO pageDTO = new DistMaterialPageDTO();
        pageDTO.setPageNum(query.getPageNum());
        pageDTO.setPageSize(query.getPageSize());
        pageDTO.setMaterialType(query.getMaterialType());
        pageDTO.setCategoryName(trimToNull(query.getCategoryName()));
        pageDTO.setTopicName(trimToNull(query.getTopicName()));
        pageDTO.setApplicableModel(trimToNull(query.getApplicableModel()));
        pageDTO.setFeatureTag(trimToNull(query.getFeatureTag()));
        pageDTO.setKeyword(trimToNull(query.getKeyword()));
        return pageDTO;
    }

    private void requireActiveSalesman(Long salesmanId) {
        DistUser salesman = salesmanId == null ? null : distUserService.getById(salesmanId);
        if (salesman == null || salesman.getRoleType() != DistUserRoleType.SALESMAN
            || Boolean.TRUE.equals(salesman.getStatus()) || salesman.getStoreId() == null) {
            throw new ServiceException("当前用户不是可用的门店业务员");
        }
        // 门店停用后，其员工不应再通过业务员端读取或使用任何业务数据。
        DistStore store = distStoreService.getById(salesman.getStoreId());
        if (store == null || !"0".equals(store.getStatus())) {
            throw new ServiceException("当前门店不存在或已停用");
        }
    }

    private void validateMaterialType(String materialType) {
        if (StringUtils.isNotEmpty(materialType) && MaterialType.getByCode(materialType) == null) {
            throw new ServiceException("素材类型不合法");
        }
    }

    private SalesmanMaterialListVO toListVO(DistMaterial material) {
        SalesmanMaterialListVO vo = new SalesmanMaterialListVO();
        vo.setId(material.getId());
        vo.setTitle(material.getTitle());
        vo.setMaterialType(material.getMaterialType() == null ? null : material.getMaterialType().getCode());
        vo.setTopicName(material.getTopicName());
        vo.setFeatureTags(material.getFeatureTags());
        vo.setCoverUrl(material.getCoverUrl());
        // 三项权限均为素材后台的原始开关值，客户端据此控制预览、保存和分享操作。
        vo.setAllowPreview(material.getAllowPreview() == null ? null : material.getAllowPreview().getCode());
        vo.setAllowSave(material.getAllowSave() == null ? null : material.getAllowSave().getCode());
        vo.setAllowShare(material.getAllowShare() == null ? null : material.getAllowShare().getCode());
        return vo;
    }

    private SalesmanMaterialDetailVO toDetailVO(DistMaterial material) {
        SalesmanMaterialDetailVO vo = new SalesmanMaterialDetailVO();
        SalesmanMaterialListVO listVO = toListVO(material);
        vo.setId(listVO.getId());
        vo.setTitle(listVO.getTitle());
        vo.setMaterialType(listVO.getMaterialType());
        vo.setTopicName(listVO.getTopicName());
        vo.setFeatureTags(listVO.getFeatureTags());
        vo.setCoverUrl(listVO.getCoverUrl());
        vo.setAllowPreview(listVO.getAllowPreview());
        vo.setAllowSave(listVO.getAllowSave());
        vo.setAllowShare(listVO.getAllowShare());
        vo.setSubTitle(material.getSubTitle());
        vo.setContentUrl(material.getContentUrl());
        vo.setContentText(material.getContentText());
        vo.setPosterWidth(material.getPosterWidth());
        vo.setPosterHeight(material.getPosterHeight());
        vo.setVideoDuration(material.getVideoDuration());
        vo.setFileSize(material.getFileSize());
        vo.setShareTitle(material.getShareTitle());
        vo.setShareDesc(material.getShareDesc());
        vo.setShareText(material.getShareText());
        vo.setPricePolicy(material.getPricePolicy());
        vo.setComplianceNotice(material.getComplianceNotice());
        return vo;
    }

    private void addIfPresent(Set<String> values, String value) {
        String normalized = trimToNull(value);
        if (normalized != null) {
            values.add(normalized);
        }
    }

}
