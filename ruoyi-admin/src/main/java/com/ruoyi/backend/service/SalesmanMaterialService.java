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
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * App 端推广素材读取服务。
 *
 * <p>当前素材库没有按门店单独隔离数据，门店业务员与门店账号看到的是同一批总部已审核、已上架且仍在有效期内的素材。
 * 因此这里统一复用 {@link IDistMaterialService} 的可见性查询，仅在当前服务补充调用账号的角色与门店有效性校验，
 * 避免车主或其他非门店角色直接访问素材接口。</p>
 */
@Service
@RequiredArgsConstructor
public class SalesmanMaterialService {

    private final IDistMaterialService distMaterialService;
    private final IDistUserService distUserService;
    private final IDistStoreService distStoreService;

    /**
     * 通用 App 入口，允许门店业务员与门店账号访问素材库。
     */
    public SalesmanMaterialPageVO listForAppViewer(Long distUserId, SalesmanMaterialQueryDTO queryDTO) {
        requireActiveMaterialViewer(distUserId);
        return listVisibleMaterials(queryDTO);
    }

    /**
     * 业务员专用入口，继续保留原有角色约束，避免业务员路由被其他账号直接复用。
     */
    public SalesmanMaterialPageVO listForSalesman(Long salesmanId, SalesmanMaterialQueryDTO queryDTO) {
        requireActiveSalesman(salesmanId);
        return listVisibleMaterials(queryDTO);
    }

    public SalesmanMaterialDetailVO getDetailForAppViewer(Long distUserId, Long materialId) {
        requireActiveMaterialViewer(distUserId);
        return getVisibleMaterialDetail(materialId);
    }

    public SalesmanMaterialDetailVO getDetailForSalesman(Long salesmanId, Long materialId) {
        requireActiveSalesman(salesmanId);
        return getVisibleMaterialDetail(materialId);
    }

    public SalesmanMaterialFilterVO listFiltersForAppViewer(Long distUserId, String materialType) {
        requireActiveMaterialViewer(distUserId);
        return listVisibleMaterialFilters(materialType);
    }

    public SalesmanMaterialFilterVO listFiltersForSalesman(Long salesmanId, String materialType) {
        requireActiveSalesman(salesmanId);
        return listVisibleMaterialFilters(materialType);
    }

    private SalesmanMaterialPageVO listVisibleMaterials(SalesmanMaterialQueryDTO queryDTO) {
        IPage<DistMaterial> page = distMaterialService.listAppPage(toPageQuery(queryDTO));

        SalesmanMaterialPageVO result = new SalesmanMaterialPageVO();
        result.setTotal(page.getTotal());
        result.setPages(page.getPages());
        result.setCurrent(page.getCurrent());
        result.setSize(page.getSize());
        result.setRecords(page.getRecords().stream().map(this::toListVO).toList());
        return result;
    }

    private SalesmanMaterialDetailVO getVisibleMaterialDetail(Long materialId) {
        DistMaterial material = distMaterialService.getAppDetail(materialId);
        if (material == null) {
            throw new ServiceException("素材不存在或当前不可用");
        }
        return toDetailVO(material);
    }

    private SalesmanMaterialFilterVO listVisibleMaterialFilters(String materialType) {
        validateMaterialType(materialType);

        // 只从当前 App 可见素材中提取筛选项，避免把草稿、驳回或已下架素材的专题/特质暴露给客户端。
        DistMaterialPageDTO query = new DistMaterialPageDTO();
        query.setMaterialType(materialType);
        List<DistMaterial> materials = distMaterialService.listAppFilterSource(query);

        Set<String> topicNames = new LinkedHashSet<>();
        Set<String> featureTags = new LinkedHashSet<>();
        for (DistMaterial material : materials) {
            addIfPresent(topicNames, material.getTopicName());
            // featureTags 在库中仍按逗号拼接保存；这里只在构造筛选项时拆分，列表和详情继续返回原始字段。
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
        requireActiveBoundUser(
            salesmanId,
            Set.of(DistUserRoleType.SALESMAN),
            "当前用户不是可用的门店业务员"
        );
    }

    private void requireActiveMaterialViewer(Long distUserId) {
        requireActiveBoundUser(
            distUserId,
            Set.of(DistUserRoleType.SALESMAN, DistUserRoleType.STORE),
            "当前用户不是可用的门店业务员或门店账号"
        );
    }

    /**
     * 素材库依附于门店体系，因此除了校验角色本身，还要确认账号绑定门店存在且门店状态可用。
     */
    private void requireActiveBoundUser(Long distUserId, Set<DistUserRoleType> allowedRoles, String invalidUserMessage) {
        DistUser distUser = distUserId == null ? null : distUserService.getById(distUserId);
        if (distUser == null || !allowedRoles.contains(distUser.getRoleType())
            || Boolean.TRUE.equals(distUser.getStatus()) || distUser.getStoreId() == null) {
            throw new ServiceException(invalidUserMessage);
        }
        ensureActiveStore(distUser.getStoreId());
    }

    private void ensureActiveStore(Long storeId) {
        DistStore store = distStoreService.getById(storeId);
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
        // 列表需要直接展示视频时长，继续返回数据库保存的秒数，不在服务端拼接展示格式。
        vo.setVideoDuration(material.getVideoDuration());
        // 预览/保存/分享三项权限继续透传后台原始开关值，由前端自行控制交互入口。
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
