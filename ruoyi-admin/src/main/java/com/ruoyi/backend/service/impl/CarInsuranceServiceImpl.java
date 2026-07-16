package com.ruoyi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ruoyi.backend.entity.domain.*;
import com.ruoyi.backend.entity.dto.*;
import com.ruoyi.backend.entity.vo.InsurancePolicyVO;
import com.ruoyi.backend.mapper.*;
import com.ruoyi.backend.service.ICarInsuranceService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/** 保险部台账服务，保单、续保和出险均以保单为唯一业务锚点。 */
@Service @RequiredArgsConstructor
public class CarInsuranceServiceImpl implements ICarInsuranceService {
    private final CarInsuranceProductMapper productMapper; private final CarInsuranceCoverageItemMapper coverageItemMapper;
    private final CarInsuranceProductCoverageMapper productCoverageMapper; private final CarInsurancePolicyMapper policyMapper;
    private final CarInsuranceMaterialMapper materialMapper; private final CarInsuranceRenewalFollowupMapper followupMapper;
    private final CarInsuranceClaimMapper claimMapper; private final DistOrderMapper orderMapper;
    private final CarOrderInfoMapper orderInfoMapper; private final DistUserMapper userMapper; private final CarVariantMapper variantMapper;

    @Override public IPage<CarInsuranceProduct> listProducts(Integer pageNum, Integer pageSize, String keyword, String status) {
        IPage<CarInsuranceProduct> page = productMapper.selectPage(new Page<CarInsuranceProduct>(safePageNum(pageNum), safePageSize(pageSize)), new LambdaQueryWrapper<CarInsuranceProduct>()
            .eq(StringUtils.hasText(status), CarInsuranceProduct::getStatus,status)
            .and(StringUtils.hasText(keyword), w -> w.like(CarInsuranceProduct::getInsurerName,keyword).or().like(CarInsuranceProduct::getProductName,keyword))
            .orderByDesc(CarInsuranceProduct::getUpdateTime));
        page.getRecords().forEach(this::fillProductCoverageItems);
        return page;
    }
    @Override @Transactional(rollbackFor=Exception.class) public Long saveProduct(InsuranceProductSaveDTO dto) {
        CarInsuranceProduct entity = dto.getId()==null ? new CarInsuranceProduct() : requireProduct(dto.getId());
        List<InsuranceProductCoverageSaveDTO> coverageItems = normalizeCoverageItems(dto);
        String coverageContent = StringUtils.hasText(dto.getCoverageContent()) ? dto.getCoverageContent().trim() : resolveCoverageSummary(coverageItems);
        if (!StringUtils.hasText(coverageContent)) throw new ServiceException("请填写保障内容摘要或至少选择一个保障项目");
        BeanUtils.copyProperties(dto,entity,"id"); entity.setInsurerName(dto.getInsurerName().trim()); entity.setProductName(dto.getProductName().trim());
        entity.setCoverageContent(coverageContent); entity.setStatus(StringUtils.hasText(dto.getStatus())?dto.getStatus():"enabled"); entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId()==null) { entity.setCreateBy(SecurityUtils.getUsername()); productMapper.insert(entity); } else productMapper.updateById(entity);
        replaceProductCoverageItems(entity.getId(), coverageItems);
        return entity.getId();
    }
    @Override @Transactional(rollbackFor=Exception.class) public void deleteProduct(Long id) {
        long used=policyMapper.selectCount(new LambdaQueryWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getProductId,id));
        if(used>0) throw new ServiceException("该保险方案已有保单引用，不能删除；请停用方案以保留历史台账");
        productCoverageMapper.delete(new LambdaQueryWrapper<CarInsuranceProductCoverage>().eq(CarInsuranceProductCoverage::getProductId, id));
        if(productMapper.deleteById(id)==0) throw new ServiceException("保险方案不存在");
    }
    @Override public IPage<CarInsuranceCoverageItem> listCoverageItems(Integer pageNum, Integer pageSize, String keyword, String status) {
        return coverageItemMapper.selectPage(new Page<CarInsuranceCoverageItem>(safePageNum(pageNum), safePageSize(pageSize)),
            new LambdaQueryWrapper<CarInsuranceCoverageItem>()
                .eq(StringUtils.hasText(status), CarInsuranceCoverageItem::getStatus, status)
                .and(StringUtils.hasText(keyword), w -> w.like(CarInsuranceCoverageItem::getItemCode, keyword)
                    .or().like(CarInsuranceCoverageItem::getItemName, keyword))
                .orderByAsc(CarInsuranceCoverageItem::getSortOrder).orderByDesc(CarInsuranceCoverageItem::getId));
    }
    @Override @Transactional(rollbackFor=Exception.class) public Long saveCoverageItem(InsuranceCoverageItemSaveDTO dto) {
        CarInsuranceCoverageItem entity = dto.getId() == null ? new CarInsuranceCoverageItem() : coverageItemMapper.selectById(dto.getId());
        if (entity == null) throw new ServiceException("保障项目不存在");
        boolean duplicate = coverageItemMapper.exists(new LambdaQueryWrapper<CarInsuranceCoverageItem>()
            .eq(CarInsuranceCoverageItem::getItemCode, dto.getItemCode().trim()).ne(entity.getId() != null, CarInsuranceCoverageItem::getId, entity.getId()));
        if (duplicate) throw new ServiceException("保障项目编码已存在");
        BeanUtils.copyProperties(dto, entity, "id");
        entity.setItemCode(dto.getItemCode().trim()); entity.setItemName(dto.getItemName().trim());
        entity.setCoverageDescription(dto.getCoverageDescription().trim()); entity.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        entity.setStatus(StringUtils.hasText(dto.getStatus()) ? dto.getStatus() : "enabled"); entity.setUpdateBy(SecurityUtils.getUsername());
        if (entity.getId() == null) { entity.setCreateBy(SecurityUtils.getUsername()); coverageItemMapper.insert(entity); } else coverageItemMapper.updateById(entity);
        return entity.getId();
    }
    @Override @Transactional(rollbackFor=Exception.class) public void deleteCoverageItem(Long id) {
        long used = productCoverageMapper.selectCount(new LambdaQueryWrapper<CarInsuranceProductCoverage>().eq(CarInsuranceProductCoverage::getCoverageItemId, id));
        if (used > 0) throw new ServiceException("该保障项目已被保险产品引用，不能删除；请先在产品中移除后再删除");
        if (coverageItemMapper.deleteById(id) == 0) throw new ServiceException("保障项目不存在");
    }
    @Override public IPage<InsurancePolicyVO> listPolicies(Integer pageNum,Integer pageSize,String keyword,String status,String expiryBefore) {
        LambdaQueryWrapper<CarInsurancePolicy> w=new LambdaQueryWrapper<CarInsurancePolicy>().eq(StringUtils.hasText(status),CarInsurancePolicy::getStatus,status)
            .and(StringUtils.hasText(keyword),x->x.like(CarInsurancePolicy::getPolicyNo,keyword).or().like(CarInsurancePolicy::getInsurerName,keyword).or().like(CarInsurancePolicy::getProductName,keyword));
        if(StringUtils.hasText(expiryBefore)) w.le(CarInsurancePolicy::getExpiryDate,LocalDate.parse(expiryBefore));
        Page<CarInsurancePolicy> source=policyMapper.selectPage(new Page<CarInsurancePolicy>(safePageNum(pageNum), safePageSize(pageSize)),w.orderByAsc(CarInsurancePolicy::getExpiryDate).orderByDesc(CarInsurancePolicy::getId));
        Page<InsurancePolicyVO> result=new Page<>(source.getCurrent(),source.getSize(),source.getTotal()); result.setRecords(source.getRecords().stream().map(p->toVo(p,false)).collect(Collectors.toList())); return result;
    }
    @Override public InsurancePolicyVO getPolicy(Long id){return toVo(requirePolicy(id),true);}
    @Override @Transactional(rollbackFor=Exception.class) public Long savePolicy(InsurancePolicySaveDTO dto) {
        if(orderMapper.selectById(dto.getOrderId())==null) throw new ServiceException("关联订单不存在");
        String status=StringUtils.hasText(dto.getStatus())?dto.getStatus():"draft";
        if("effective".equals(status) && (dto.getEffectiveDate()==null||dto.getExpiryDate()==null||!dto.getExpiryDate().isAfter(dto.getEffectiveDate()))) throw new ServiceException("生效保单必须填写有效且晚于生效日的到期日期");
        CarInsurancePolicy entity=dto.getId()==null?new CarInsurancePolicy():requirePolicy(dto.getId());
        if(entity.getId()!=null&&!entity.getOrderId().equals(dto.getOrderId())) throw new ServiceException("已建档保单不允许变更关联订单");
        if(dto.getProductId()!=null&&productMapper.selectById(dto.getProductId())==null) throw new ServiceException("保险方案不存在");
        BeanUtils.copyProperties(dto,entity,"id"); entity.setStatus(status); entity.setPolicyNo(dto.getPolicyNo().trim()); entity.setInsurerName(dto.getInsurerName().trim()); entity.setProductName(dto.getProductName().trim()); entity.setUpdateBy(SecurityUtils.getUsername());
        if(entity.getId()==null){entity.setCreateBy(SecurityUtils.getUsername()); policyMapper.insert(entity);} else policyMapper.updateById(entity);
        syncOrderInsuranceExpiry(entity); return entity.getId();
    }
    @Override @Transactional(rollbackFor=Exception.class) public void addFollowup(InsuranceFollowupSaveDTO dto){
        requirePolicy(dto.getPolicyId()); CarInsuranceRenewalFollowup e=new CarInsuranceRenewalFollowup(); BeanUtils.copyProperties(dto,e); e.setFollowupDate(dto.getFollowupDate()==null?LocalDate.now():dto.getFollowupDate()); e.setFollowupStatus(StringUtils.hasText(dto.getFollowupStatus())?dto.getFollowupStatus():"pending"); e.setFollowupContent(dto.getFollowupContent().trim()); e.setHandlerSysUserId(SecurityUtils.getUserId()); e.setCreateBy(SecurityUtils.getUsername()); followupMapper.insert(e);
    }
    @Override @Transactional(rollbackFor=Exception.class) public void addMaterial(InsuranceMaterialSaveDTO dto){
        requirePolicy(dto.getPolicyId());
        String objectKey = dto.getObjectKey().trim();
        // 归档材料必须来自保险资料上传目录，防止将其他业务的私有对象越权挂接到保单。
        if (!objectKey.startsWith("insurance/material/")) throw new ServiceException("保单资料必须通过保险资料上传入口上传");
        long existing = materialMapper.selectCount(new LambdaQueryWrapper<CarInsuranceMaterial>().eq(CarInsuranceMaterial::getPolicyId,dto.getPolicyId()).eq(CarInsuranceMaterial::getObjectKey,objectKey));
        if (existing > 0) throw new ServiceException("该资料已归档，请勿重复提交");
        CarInsuranceMaterial entity = new CarInsuranceMaterial(); BeanUtils.copyProperties(dto,entity); entity.setMaterialType(dto.getMaterialType().trim()); entity.setFileName(dto.getFileName().trim()); entity.setObjectKey(objectKey); entity.setCreateBy(SecurityUtils.getUsername()); materialMapper.insert(entity);
    }
    @Override @Transactional(rollbackFor=Exception.class) public void addClaim(InsuranceClaimSaveDTO dto){
        requirePolicy(dto.getPolicyId()); CarInsuranceClaim e=new CarInsuranceClaim(); BeanUtils.copyProperties(dto,e); e.setStatus(StringUtils.hasText(dto.getStatus())?dto.getStatus():"reported"); e.setDescription(dto.getDescription().trim()); e.setCreateBy(SecurityUtils.getUsername()); claimMapper.insert(e);
    }
    private void syncOrderInsuranceExpiry(CarInsurancePolicy policy){
        if(!"effective".equals(policy.getStatus())) return;
        CarOrderInfo info=orderInfoMapper.selectById(policy.getOrderId()); if(info==null) return;
        // 同一订单可存在交强险和商业险，仅采用最晚有效保单日期，避免短期附加险覆盖年度主保单提醒。
        LocalDate latest=policyMapper.selectList(new LambdaQueryWrapper<CarInsurancePolicy>().eq(CarInsurancePolicy::getOrderId,policy.getOrderId()).eq(CarInsurancePolicy::getStatus,"effective").isNotNull(CarInsurancePolicy::getExpiryDate)).stream().map(CarInsurancePolicy::getExpiryDate).max(LocalDate::compareTo).orElse(null);
        info.setInsuranceExpireDate(latest); info.setInsuranceExpireDays(latest==null?null:(int)java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(),latest)); orderInfoMapper.updateById(info);
    }
    private InsurancePolicyVO toVo(CarInsurancePolicy p,boolean details){
        InsurancePolicyVO vo=new InsurancePolicyVO(); BeanUtils.copyProperties(p,vo); CarOrder order=orderMapper.selectById(p.getOrderId());
        if(order!=null){vo.setOrderNo(order.getOrderNo()); DistUser u=order.getCustomerUserId()==null?null:userMapper.selectById(order.getCustomerUserId()); vo.setCustomerName(u==null?null:(StringUtils.hasText(u.getRealName())?u.getRealName():u.getUsername())); CarOrderInfo info=orderInfoMapper.selectById(order.getId()); CarVariant v=info==null||info.getVariantId()==null?null:variantMapper.selectById(info.getVariantId()); vo.setVariantName(v==null?null:v.getName());}
        if(details){vo.setMaterials(materialMapper.selectList(new LambdaQueryWrapper<CarInsuranceMaterial>().eq(CarInsuranceMaterial::getPolicyId,p.getId()).orderByDesc(CarInsuranceMaterial::getId))); vo.setFollowups(followupMapper.selectList(new LambdaQueryWrapper<CarInsuranceRenewalFollowup>().eq(CarInsuranceRenewalFollowup::getPolicyId,p.getId()).orderByDesc(CarInsuranceRenewalFollowup::getFollowupDate))); vo.setClaims(claimMapper.selectList(new LambdaQueryWrapper<CarInsuranceClaim>().eq(CarInsuranceClaim::getPolicyId,p.getId()).orderByDesc(CarInsuranceClaim::getAccidentDate)));} return vo;
    }
    private String resolveCoverageSummary(List<InsuranceProductCoverageSaveDTO> coverageItems) {
        if (coverageItems == null || coverageItems.isEmpty()) return "";
        List<CarInsuranceCoverageItem> items = coverageItemMapper.selectBatchIds(coverageItems.stream().map(InsuranceProductCoverageSaveDTO::getCoverageItemId).filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList()));
        return items.stream().map(CarInsuranceCoverageItem::getItemName).collect(Collectors.joining("、"));
    }
    private List<InsuranceProductCoverageSaveDTO> normalizeCoverageItems(InsuranceProductSaveDTO dto) {
        if (dto.getCoverageItems() != null) return dto.getCoverageItems();
        if (dto.getCoverageItemIds() == null) return java.util.Collections.emptyList();
        return dto.getCoverageItemIds().stream().filter(java.util.Objects::nonNull).map(id -> {
            InsuranceProductCoverageSaveDTO item = new InsuranceProductCoverageSaveDTO();
            item.setCoverageItemId(id); item.setPremiumCents(0L); item.setBasicDefault(false); return item;
        }).collect(Collectors.toList());
    }
    private void replaceProductCoverageItems(Long productId, List<InsuranceProductCoverageSaveDTO> coverageItems) {
        productCoverageMapper.delete(new LambdaQueryWrapper<CarInsuranceProductCoverage>().eq(CarInsuranceProductCoverage::getProductId, productId));
        if (coverageItems == null || coverageItems.isEmpty()) return;
        List<Long> distinctIds = coverageItems.stream().map(InsuranceProductCoverageSaveDTO::getCoverageItemId).filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinctIds.size() != coverageItems.size()) throw new ServiceException("保障项目不能重复选择");
        List<CarInsuranceCoverageItem> items = coverageItemMapper.selectBatchIds(distinctIds);
        if (items.size() != distinctIds.size()) throw new ServiceException("选择的保障项目不存在");
        for (int index = 0; index < coverageItems.size(); index++) {
            InsuranceProductCoverageSaveDTO item = coverageItems.get(index);
            if (item.getPremiumCents() == null || item.getPremiumCents() < 0) throw new ServiceException("保障项目保费不能小于0");
            CarInsuranceProductCoverage relation = new CarInsuranceProductCoverage();
            relation.setProductId(productId); relation.setCoverageItemId(item.getCoverageItemId()); relation.setPremiumCents(item.getPremiumCents());
            relation.setBasicDefault(Boolean.TRUE.equals(item.getBasicDefault())); relation.setSortOrder(index);
            relation.setCreateBy(SecurityUtils.getUsername()); productCoverageMapper.insert(relation);
        }
    }
    private void fillProductCoverageItems(CarInsuranceProduct product) {
        List<CarInsuranceProductCoverage> relations = productCoverageMapper.selectList(new LambdaQueryWrapper<CarInsuranceProductCoverage>()
            .eq(CarInsuranceProductCoverage::getProductId, product.getId()).orderByAsc(CarInsuranceProductCoverage::getSortOrder));
        List<Long> ids = relations.stream().map(CarInsuranceProductCoverage::getCoverageItemId).collect(Collectors.toList());
        product.setCoverageItemIds(ids);
        product.setCoverageItems(relations);
        if (ids.isEmpty()) { product.setCoverageItemNames(java.util.Collections.emptyList()); return; }
        java.util.Map<Long, String> names = coverageItemMapper.selectBatchIds(ids).stream()
            .collect(Collectors.toMap(CarInsuranceCoverageItem::getId, CarInsuranceCoverageItem::getItemName));
        product.setCoverageItemNames(ids.stream().map(names::get).filter(java.util.Objects::nonNull).collect(Collectors.toList()));
    }
    private int safePageNum(Integer value){return value==null||value<1?1:value;}
    private int safePageSize(Integer value){return value==null||value<1?10:Math.min(value,50);}
    private CarInsuranceProduct requireProduct(Long id){CarInsuranceProduct e=productMapper.selectById(id);if(e==null)throw new ServiceException("保险方案不存在");return e;}
    private CarInsurancePolicy requirePolicy(Long id){CarInsurancePolicy e=policyMapper.selectById(id);if(e==null)throw new ServiceException("保单不存在");return e;}
}
