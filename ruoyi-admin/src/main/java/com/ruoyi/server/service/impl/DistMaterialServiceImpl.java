package com.ruoyi.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.server.entity.domain.DistMaterial;
import com.ruoyi.server.entity.domain.CarModel;
import com.ruoyi.server.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.server.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.server.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.server.entity.dto.DistMaterialPageDTO;
import com.ruoyi.server.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.server.entity.vo.DistMaterialFormOptionsVO;
import com.ruoyi.server.entity.vo.DistMaterialManageVO;
import com.ruoyi.server.entity.vo.DistMaterialExportVO;
import com.ruoyi.server.enums.CommonPowerStatus;
import com.ruoyi.server.enums.MaterialType;
import com.ruoyi.server.mapper.DistMaterialMapper;
import com.ruoyi.server.service.IDistMaterialService;
import com.ruoyi.server.service.ICarModelService;
import com.ruoyi.extend.service.ObjectStorageService;
import com.ruoyi.extend.util.JavaCvMediaUtil;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.PageUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.BeanUtils;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.concurrent.RejectedExecutionException;

import static org.apache.commons.lang3.StringUtils.defaultString;
import static org.apache.commons.lang3.StringUtils.trim;
import static org.apache.commons.lang3.StringUtils.trimToNull;
import static com.ruoyi.server.utils.EnumUtils.resolveEnum;

@Service
public class DistMaterialServiceImpl extends ServiceImpl<DistMaterialMapper, DistMaterial> implements IDistMaterialService {

    private static final Logger log = LoggerFactory.getLogger(DistMaterialServiceImpl.class);

    private final ObjectStorageService objectStorageService;
    private final TaskExecutor taskExecutor;
    private final ICarModelService carModelService;

    public DistMaterialServiceImpl(ObjectStorageService objectStorageService,
                                   @Qualifier("threadPoolTaskExecutor") TaskExecutor taskExecutor,
                                   ICarModelService carModelService) {
        this.objectStorageService = objectStorageService;
        this.taskExecutor = taskExecutor;
        this.carModelService = carModelService;
    }

    private static final Pattern PRICE_PATTERN = Pattern.compile("(\\d+(\\.\\d+)?)\\s*元");
    private static final List<String> MATERIAL_CATEGORIES = List.of("新品上市", "门店活动");
    private static final int MAX_FEATURE_TAG_COUNT = 10;
    private static final int MAX_FEATURE_TAG_LENGTH = 20;

    @Override
    public void addMaterial(DistMaterialAdminSaveDTO saveDTO) {
        addMaterial(toEntity(saveDTO));
    }

    @Override
    public void editMaterial(DistMaterialAdminSaveDTO saveDTO) {
        editMaterial(toEntity(saveDTO));
    }

    private DistMaterial toEntity(DistMaterialAdminSaveDTO saveDTO) {
        DistMaterial material = new DistMaterial();
        BeanUtils.copyProperties(saveDTO, material);
        MaterialType materialType = MaterialType.getByCode(saveDTO.getMaterialType());
        if (materialType == null) {
            throw new ServiceException("素材类型不合法");
        }
        material.setMaterialType(materialType);
        material.setAllowPreview(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowPreview(), "素材权限配置不合法"));
        material.setAllowSave(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowSave(), "素材权限配置不合法"));
        material.setAllowShare(resolveEnum(CommonPowerStatus.class, saveDTO.getAllowShare(), "素材权限配置不合法"));
        return material;
    }

    /**
     * 后台素材分页查询，聚焦素材类型、审核状态、上架状态和主题标签等维度。
     */
    @Override
    public IPage<DistMaterialManageVO> listPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(PageUtils.normalizePageNum(pageDTO.getPageNum()),
            PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100));
        return page(page, buildAdminQueryWrapper(pageDTO)).convert(this::toManageVO);
    }

    @Override
    public DistMaterialManageVO getManageInfo(Long id) {
        DistMaterial material = getById(id);
        if (material == null) {
            throw new ServiceException("营销素材不存在");
        }
        return toManageVO(material);
    }

    private DistMaterialManageVO toManageVO(DistMaterial material) {
        DistMaterialManageVO vo = new DistMaterialManageVO();
        BeanUtils.copyProperties(material, vo);
        return vo;
    }

    /**
     * 非分页查询复用后台筛选逻辑，保持导出和列表的口径一致。
     */
    @Override
    public List<DistMaterial> listByQuery(DistMaterialPageDTO pageDTO) {
        return list(buildAdminQueryWrapper(pageDTO));
    }

    @Override
    public List<DistMaterialExportVO> listExportData(DistMaterialPageDTO pageDTO) {
        return listByQuery(pageDTO).stream().map(this::toExportVO).toList();
    }

    private DistMaterialExportVO toExportVO(DistMaterial material) {
        DistMaterialExportVO row = new DistMaterialExportVO();
        row.setId(material.getId());
        row.setTitle(material.getTitle());
        row.setMaterialTypeText(material.getMaterialType() == null ? "-" : material.getMaterialType().getMessage());
        row.setCategoryName(material.getCategoryName());
        row.setTopicName(material.getTopicName());
        row.setApplicableModel(StringUtils.isBlank(material.getApplicableModel()) ? "全部车型" : material.getApplicableModel());
        row.setShareTitle(material.getShareTitle());
        row.setShareText(material.getShareText());
        row.setAuditStatusText(formatMaterialAuditStatus(material.getAuditStatus()));
        row.setStatusText(formatMaterialStatus(material.getStatus()));
        row.setPublishStartTime(material.getPublishStartTime());
        row.setPublishEndTime(material.getPublishEndTime());
        row.setAllowPreviewText(formatPowerStatus(material.getAllowPreview()));
        row.setAllowSaveText(formatPowerStatus(material.getAllowSave()));
        row.setAllowShareText(formatPowerStatus(material.getAllowShare()));
        return row;
    }

    private String formatMaterialAuditStatus(String status) {
        if (status == null) {
            return "-";
        }
        return switch (status) {
            case "0" -> "待审核";
            case "1" -> "审核通过";
            case "2" -> "已驳回";
            default -> status;
        };
    }

    private String formatMaterialStatus(String status) {
        if (status == null) {
            return "-";
        }
        return switch (status) {
            case "0" -> "已上架";
            case "1" -> "已下架";
            case "2" -> "草稿";
            default -> status;
        };
    }

    private String formatPowerStatus(CommonPowerStatus status) {
        if (status == null) {
            return "未设置";
        }
        return status == CommonPowerStatus.ENABLED ? "允许" : "不允许";
    }

    /**
     * 新增素材时先归一化字段并补齐默认能力开关，再执行完整业务校验。
     */
    @Override
    public void addMaterial(DistMaterial material) {
        normalizeMaterial(material);
        fillDefaultFields(material);
        clearSubmittedMediaMetadata(material);
        validateMaterial(material);
        checkTitleUnique(material);
        material.setCreateBy(SecurityUtils.getUsername());
        if (!save(material)) {
            throw new ServiceException("新增营销素材失败");
        }
        submitMediaMetadataTask(material);
    }

    /**
     * 编辑素材沿用新增时的校验链路，但会先校验素材本身是否存在。
     */
    @Override
    public void editMaterial(DistMaterial material) {
        if (material.getId() == null) {
            throw new ServiceException("素材ID不能为空");
        }
        DistMaterial current = getById(material.getId());
        if (current == null) {
            throw new ServiceException("素材不存在");
        }
        normalizeMaterial(material);
        fillDefaultFields(material);
        clearSubmittedMediaMetadata(material);
        validateMaterial(material);
        checkTitleUnique(material);
        material.setUpdateBy(SecurityUtils.getUsername());
        if (!updateById(material)) {
            throw new ServiceException("修改营销素材失败");
        }
        // MyBatis-Plus 默认不会更新 null 值；清空车型时显式写回 null，确保旧的车型限制不会残留。
        if (material.getApplicableModel() == null) {
            update(new LambdaUpdateWrapper<DistMaterial>()
                .eq(DistMaterial::getId, material.getId())
                .set(DistMaterial::getApplicableModel, null));
        }
        // MyBatis-Plus 默认不会更新 null 值。显式清空旧元数据，避免素材改为文章或替换文件后仍展示上一个文件的尺寸、时长。
        clearPersistedMediaMetadata(material);
        submitMediaMetadataTask(material);
    }

    /**
     * 已上架素材不允许直接删除，避免线上仍可见内容被后台硬删。
     */
    @Override
    public void removeMaterial(Long[] ids) {
        List<DistMaterial> materials = listByIds(Arrays.asList(ids));
        boolean hasPublished = materials.stream().anyMatch(item -> "0".equals(item.getStatus()));
        if (hasPublished) {
            throw new ServiceException("存在已上架素材，请先下架后再删除");
        }
        if (!removeByIds(Arrays.asList(ids))) {
            throw new ServiceException("删除营销素材失败");
        }
    }

    /**
     * 审核阶段只改动审核相关字段；驳回未上架素材时会顺手把状态恢复到草稿态。
     */
    @Override
    public void auditMaterial(DistMaterialAuditDTO auditDTO) {
        DistMaterial material = requireMaterial(auditDTO.getId());
        if (!"1".equals(auditDTO.getAuditStatus()) && !"2".equals(auditDTO.getAuditStatus())) {
            throw new ServiceException("审核状态不合法");
        }
        // 驳回原因是运营修改并重新提交的依据，不能只依赖前端校验，避免直接调用接口时留下无原因的驳回记录。
        if ("2".equals(auditDTO.getAuditStatus()) && StringUtils.isEmpty(trim(auditDTO.getAuditRemark()))) {
            throw new ServiceException("驳回原因不能为空");
        }
        if ("0".equals(material.getStatus()) && "2".equals(auditDTO.getAuditStatus())) {
            throw new ServiceException("已上架素材请先下架，再执行驳回");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, auditDTO.getId())
            .set(DistMaterial::getAuditStatus, auditDTO.getAuditStatus())
            .set(DistMaterial::getAuditBy, SecurityUtils.getUsername())
            .set(DistMaterial::getAuditTime, LocalDateTime.now())
            .set(DistMaterial::getAuditRemark, trim(auditDTO.getAuditRemark()))
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        // 审核驳回且当前并未上架时，回退到待编辑/待重新提交状态。
        if ("2".equals(auditDTO.getAuditStatus()) && !"1".equals(material.getStatus())) {
            updateWrapper.set(DistMaterial::getStatus, "2");
        }
        // 重新上架时要把上次下架痕迹清空，避免运营侧误读当前状态。
        if (!update(updateWrapper)) {
            throw new ServiceException("审核营销素材失败");
        }
    }

    /**
     * 上架前除了时间窗校验，还要再次确认素材内容完整且审核已通过。
     */
    @Override
    public void publishMaterial(DistMaterialPublishDTO publishDTO) {
        DistMaterial material = requireMaterial(publishDTO.getId());
        validatePublishWindow(publishDTO.getPublishStartTime(), publishDTO.getPublishEndTime());
        validateMaterial(material);
        if (isMediaMaterial(material) && !isMediaMetadataReady(material)) {
            throw new ServiceException("媒体信息仍在解析或解析失败，暂不能上架");
        }
        if (!"1".equals(material.getAuditStatus())) {
            throw new ServiceException("素材审核通过后才能上架");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, publishDTO.getId())
            .set(DistMaterial::getStatus, "0")
            .set(DistMaterial::getPublishStartTime, publishDTO.getPublishStartTime())
            .set(DistMaterial::getPublishEndTime, publishDTO.getPublishEndTime())
            .set(DistMaterial::getPublishedBy, SecurityUtils.getUsername())
            .set(DistMaterial::getPublishedTime, LocalDateTime.now())
            .set(DistMaterial::getOfflineBy, "")
            .set(DistMaterial::getOfflineTime, null)
            .set(DistMaterial::getOfflineReason, null)
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        if (!update(updateWrapper)) {
            throw new ServiceException("上架营销素材失败");
        }
    }

    /**
     * 下架只允许命中当前在线素材，并记录下架人和原因。
     */
    @Override
    public void offlineMaterial(DistMaterialOfflineDTO offlineDTO) {
        DistMaterial material = requireMaterial(offlineDTO.getId());
        if (!"0".equals(material.getStatus())) {
            throw new ServiceException("当前素材未上架，无需下架");
        }
        LambdaUpdateWrapper<DistMaterial> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(DistMaterial::getId, offlineDTO.getId())
            .set(DistMaterial::getStatus, "1")
            .set(DistMaterial::getOfflineBy, SecurityUtils.getUsername())
            .set(DistMaterial::getOfflineTime, LocalDateTime.now())
            .set(DistMaterial::getOfflineReason, trim(offlineDTO.getOfflineReason()))
            .set(DistMaterial::getUpdateBy, SecurityUtils.getUsername())
            .set(DistMaterial::getUpdateTime, LocalDateTime.now());
        if (!update(updateWrapper)) {
            throw new ServiceException("下架营销素材失败");
        }
    }

    /**
     * App 端查询只返回审核通过且处于有效上架窗口内的素材。
     */
    @Override
    public IPage<DistMaterial> listAppPage(DistMaterialPageDTO pageDTO) {
        Page<DistMaterial> page = new Page<>(PageUtils.normalizePageNum(pageDTO.getPageNum()),
            PageUtils.normalizePageSize(pageDTO.getPageSize(), 10, 100));
        return page(page, buildAppQueryWrapper(pageDTO));
    }

    /**
     * 筛选项查询与列表共用完全相同的可见性条件，只选择专题、特质两列。
     * 不能通过后台查询入口取数，否则草稿、下架或已过期素材的筛选条件会泄露到业务员端。
     */
    @Override
    public List<DistMaterial> listAppFilterSource(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = buildAppQueryWrapper(pageDTO);
        queryWrapper.select(DistMaterial::getTopicName, DistMaterial::getFeatureTags);
        return list(queryWrapper);
    }

    @Override
    public DistMaterialFormOptionsVO listFormOptions() {
        List<CarModel> activeModels = carModelService.list(new LambdaQueryWrapper<CarModel>()
            .select(CarModel::getName)
            .eq(CarModel::getIsActive, Boolean.TRUE)
            .orderByAsc(CarModel::getSortOrder)
            .orderByAsc(CarModel::getId));
        DistMaterialFormOptionsVO options = new DistMaterialFormOptionsVO();
        options.setApplicableModels(distinctNonBlank(activeModels.stream().map(CarModel::getName)));
        return options;
    }

    private LambdaQueryWrapper<DistMaterial> buildAppQueryWrapper(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = new LambdaQueryWrapper<>();
        MaterialType materialType = resolveMaterialTypeIfPresent(pageDTO.getMaterialType());
        queryWrapper.eq(DistMaterial::getStatus, "0");
        queryWrapper.eq(DistMaterial::getAuditStatus, "1");
        queryWrapper.eq(materialType != null, DistMaterial::getMaterialType, materialType);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCategoryName()), DistMaterial::getCategoryName, pageDTO.getCategoryName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTopicName()), DistMaterial::getTopicName, pageDTO.getTopicName());
        // 标签以英文逗号拼接存储；FIND_IN_SET 通过参数绑定精确匹配，避免“SUV”命中“大型SUV”。
        queryWrapper.apply(StringUtils.isNotEmpty(pageDTO.getFeatureTag()), "FIND_IN_SET({0}, feature_tags)", pageDTO.getFeatureTag());
        String applicableModel = trimToNull(pageDTO.getApplicableModel());
        if (StringUtils.isNotEmpty(applicableModel)) {
            // 未指定车型的素材视为全车型通用，按具体车型筛选时也必须保留。
            queryWrapper.and(wrapper -> wrapper
                .isNull(DistMaterial::getApplicableModel)
                .or()
                .eq(DistMaterial::getApplicableModel, "")
                .or()
                .like(DistMaterial::getApplicableModel, applicableModel));
        }
        queryWrapper.and(StringUtils.isNotEmpty(pageDTO.getKeyword()), wrapper -> wrapper
            .like(DistMaterial::getTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getShareTitle, pageDTO.getKeyword())
            .or()
            .like(DistMaterial::getFeatureTags, pageDTO.getKeyword()));
        LocalDateTime now = LocalDateTime.now();
        // 上架开始/结束时间都允许为空，空值表示对应边界不设限。
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishStartTime).or().le(DistMaterial::getPublishStartTime, now));
        queryWrapper.and(wrapper -> wrapper.isNull(DistMaterial::getPublishEndTime).or().ge(DistMaterial::getPublishEndTime, now));
        queryWrapper.orderByAsc(DistMaterial::getSortOrder);
        queryWrapper.orderByDesc(DistMaterial::getPublishedTime);
        queryWrapper.orderByDesc(DistMaterial::getCreateTime);
        return queryWrapper;
    }

    /**
     * App 明细在读取时再次校验素材是否仍然有效，避免列表和详情跨时刻状态不一致。
     */
    @Override
    public DistMaterial getAppDetail(Long id) {
        DistMaterial material = getById(id);
        if (material == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        boolean validStatus = "0".equals(material.getStatus()) && "1".equals(material.getAuditStatus());
        boolean validStart = material.getPublishStartTime() == null || !material.getPublishStartTime().isAfter(now);
        boolean validEnd = material.getPublishEndTime() == null || !material.getPublishEndTime().isBefore(now);
        return validStatus && validStart && validEnd ? material : null;
    }

    /**
     * 后台查询支持按素材基础属性、审核态和上架态做组合筛选。
     */
    private LambdaQueryWrapper<DistMaterial> buildAdminQueryWrapper(DistMaterialPageDTO pageDTO) {
        LambdaQueryWrapper<DistMaterial> queryWrapper = new LambdaQueryWrapper<>();
        MaterialType materialType = resolveMaterialTypeIfPresent(pageDTO.getMaterialType());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTitle()), DistMaterial::getTitle, pageDTO.getTitle());
        queryWrapper.eq(materialType != null, DistMaterial::getMaterialType, materialType);
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getCategoryName()), DistMaterial::getCategoryName, pageDTO.getCategoryName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getTopicName()), DistMaterial::getTopicName, pageDTO.getTopicName());
        queryWrapper.like(StringUtils.isNotEmpty(pageDTO.getApplicableModel()), DistMaterial::getApplicableModel, pageDTO.getApplicableModel());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getAuditStatus()), DistMaterial::getAuditStatus, pageDTO.getAuditStatus());
        queryWrapper.eq(StringUtils.isNotEmpty(pageDTO.getStatus()), DistMaterial::getStatus, pageDTO.getStatus());
        queryWrapper.orderByAsc(DistMaterial::getSortOrder);
        queryWrapper.orderByDesc(DistMaterial::getPublishedTime);
        queryWrapper.orderByDesc(DistMaterial::getCreateTime);
        return queryWrapper;
    }

    /**
     * 素材标题在同一素材类型下必须唯一，避免运营位或分享链路出现同名混淆。
     */
    private void checkTitleUnique(DistMaterial material) {
        Long currentId = material.getId() == null ? -1L : material.getId();
        DistMaterial existing = getOne(new LambdaQueryWrapper<DistMaterial>()
            .eq(DistMaterial::getMaterialType, material.getMaterialType())
            .eq(DistMaterial::getTitle, material.getTitle())
            .ne(DistMaterial::getId, currentId)
            .last("limit 1"));
        if (existing != null) {
            throw new ServiceException("同类型下素材标题已存在，请调整后重试");
        }
    }

    private DistMaterial requireMaterial(Long id) {
        if (id == null) {
            throw new ServiceException("素材ID不能为空");
        }
        DistMaterial material = getById(id);
        if (material == null) {
            throw new ServiceException("素材不存在");
        }
        return material;
    }

    private MaterialType resolveMaterialTypeIfPresent(String code) {
        if (StringUtils.isEmpty(code)) {
            return null;
        }
        MaterialType materialType = MaterialType.getByCode(code);
        if (materialType == null) {
            throw new ServiceException("素材类型不合法");
        }
        return materialType;
    }

    private void fillDefaultFields(DistMaterial material) {
        if (material.getAllowPreview() == null) {
            material.setAllowPreview(CommonPowerStatus.ENABLED);
        }
        if (material.getAllowSave() == null) {
            material.setAllowSave(CommonPowerStatus.ENABLED);
        }
        if (material.getAllowShare() == null) {
            material.setAllowShare(CommonPowerStatus.ENABLED);
        }
        if (StringUtils.isEmpty(material.getAuditStatus())) {
            material.setAuditStatus("0");
        }
        if (StringUtils.isEmpty(material.getStatus())) {
            material.setStatus("2");
        }
        if (material.getSortOrder() == null) {
            material.setSortOrder(0);
        }
        if (material.getAuditBy() == null) {
            material.setAuditBy("");
        }
        if (material.getPublishedBy() == null) {
            material.setPublishedBy("");
        }
        if (material.getOfflineBy() == null) {
            material.setOfflineBy("");
        }
    }

    private void normalizeMaterial(DistMaterial material) {
        material.setTitle(trim(material.getTitle()));
        material.setSubTitle(trim(material.getSubTitle()));
        material.setCategoryName(trim(material.getCategoryName()));
        material.setTopicName(trim(material.getTopicName()));
        material.setFeatureTags(normalizeFeatureTags(material.getFeatureTags()));
        // 空白值统一成 null，作为“全车型通用”的持久化语义。
        material.setApplicableModel(trimToNull(material.getApplicableModel()));
        material.setCoverUrl(trim(material.getCoverUrl()));
        material.setContentUrl(trim(material.getContentUrl()));
        material.setContentText(trim(material.getContentText()));
        material.setShareTitle(trim(material.getShareTitle()));
        material.setShareDesc(trim(material.getShareDesc()));
        material.setShareText(trim(material.getShareText()));
        material.setPricePolicy(trim(material.getPricePolicy()));
        material.setComplianceNotice(trim(material.getComplianceNotice()));
        material.setRemark(trim(material.getRemark()));
    }

    /** 前端字段仅为页面回显，保存时必须清空；媒体任务完成后再以实际文件结果回填。 */
    private void clearSubmittedMediaMetadata(DistMaterial material) {
        material.setPosterWidth(null);
        material.setPosterHeight(null);
        material.setVideoDuration(null);
        material.setFileSize(null);
    }

    /**
     * 将对象存储下载和 JavaCV 解码交给共享线程池执行。保存接口只落库并提交任务，
     * 因此视频体积、网络抖动和 FFmpeg 初始化不会占用用户请求线程。
     */
    private void submitMediaMetadataTask(DistMaterial material) {
        if (!isMediaMaterial(material)) {
            return;
        }
        Long materialId = material.getId();
        MaterialType materialType = material.getMaterialType();
        String contentUrl = material.getContentUrl();
        try {
            taskExecutor.execute(() -> processMediaMetadata(materialId, materialType, contentUrl));
        } catch (RejectedExecutionException exception) {
            // 保存已成功时不能因线程池饱和把成功结果改成异常；记录日志后可通过重新保存重试。
            log.error("营销素材媒体解析任务提交失败，素材ID：{}，文件：{}", materialId, contentUrl, exception);
        }
    }

    private void clearPersistedMediaMetadata(DistMaterial material) {
        update(new LambdaUpdateWrapper<DistMaterial>()
            .eq(DistMaterial::getId, material.getId())
            .set(DistMaterial::getPosterWidth, null)
            .set(DistMaterial::getPosterHeight, null)
            .set(DistMaterial::getVideoDuration, null)
            .set(DistMaterial::getFileSize, null));
    }

    private void processMediaMetadata(Long materialId, MaterialType materialType, String contentUrl) {
        Path localFile = null;
        try {
            localFile = objectStorageService.downloadPublicObjectToTemporaryFile(contentUrl);
            LambdaUpdateWrapper<DistMaterial> update = new LambdaUpdateWrapper<DistMaterial>()
                .eq(DistMaterial::getId, materialId)
                // 编辑后旧任务晚到时不得覆盖新文件的解析结果。
                .eq(DistMaterial::getContentUrl, contentUrl)
                .set(DistMaterial::getFileSize, Files.size(localFile));
            if (materialType == MaterialType.POSTER) {
                JavaCvMediaUtil.ImageSize size = JavaCvMediaUtil.getImageSize(localFile.toString());
                update.set(DistMaterial::getPosterWidth, size.width())
                    .set(DistMaterial::getPosterHeight, size.height())
                    .set(DistMaterial::getVideoDuration, null);
            } else if (materialType == MaterialType.VIDEO) {
                long durationSeconds = Math.max(1L, (JavaCvMediaUtil.getVideoDurationMillis(localFile.toString()) + 999L) / 1000L);
                if (durationSeconds > Integer.MAX_VALUE) {
                    throw new ServiceException("视频时长超出可保存范围");
                }
                update.set(DistMaterial::getPosterWidth, null)
                    .set(DistMaterial::getPosterHeight, null)
                    .set(DistMaterial::getVideoDuration, (int) durationSeconds);
            }
            update(update);
        } catch (Exception exception) {
            log.error("营销素材媒体信息解析失败，素材ID：{}，文件：{}", materialId, contentUrl, exception);
        } finally {
            deleteTemporaryMediaFileQuietly(localFile);
        }
    }

    private void deleteTemporaryMediaFileQuietly(Path localFile) {
        if (localFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(localFile);
        } catch (IOException ignored) {
            // 清理失败不能覆盖已经得到的媒体解析结果，临时目录会由系统后续回收。
        }
    }

    private boolean isMediaMaterial(DistMaterial material) {
        return material.getMaterialType() == MaterialType.POSTER || material.getMaterialType() == MaterialType.VIDEO;
    }

    private List<String> distinctNonBlank(java.util.stream.Stream<String> values) {
        return values.map(org.apache.commons.lang3.StringUtils::trim)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .sorted()
            .collect(Collectors.toList());
    }

    /**
     * 标签在数据库中继续使用英文逗号存储，以兼容现有 App 筛选和历史数据。服务端统一拆分、
     * 去空白和去重，因此即使调用方绕过管理端直接提交中文逗号、空标签或重复标签，也不会
     * 形成不可预测的数据。数量和单项长度同时受限，避免任意请求把 varchar(255) 字段写爆。
     */
    private String normalizeFeatureTags(String value) {
        List<String> tags = splitFeatureTags(value);
        if (tags.size() > MAX_FEATURE_TAG_COUNT) {
            throw new ServiceException("标签最多添加" + MAX_FEATURE_TAG_COUNT + "个");
        }
        for (String tag : tags) {
            if (tag.length() > MAX_FEATURE_TAG_LENGTH) {
                throw new ServiceException("单个标签不能超过" + MAX_FEATURE_TAG_LENGTH + "个字符");
            }
        }
        return String.join(",", tags);
    }

    /**
     * 同时兼容历史英文逗号和用户粘贴的中文逗号，并按首次出现顺序去重。
     */
    private List<String> splitFeatureTags(String value) {
        if (StringUtils.isEmpty(value)) {
            return List.of();
        }
        return Arrays.stream(value.split("[,，]"))
            .map(org.apache.commons.lang3.StringUtils::trim)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .collect(Collectors.toList());
    }

    private boolean isMediaMetadataReady(DistMaterial material) {
        if (material.getMaterialType() == MaterialType.POSTER) {
            return material.getPosterWidth() != null && material.getPosterHeight() != null && material.getFileSize() != null;
        }
        return material.getMaterialType() == MaterialType.VIDEO
            && material.getVideoDuration() != null && material.getFileSize() != null;
    }

    /**
     * 素材校验会同时覆盖基础字段、类型特定要求、分享要求和合规要求。
     */
    private void validateMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getTitle())) {
            throw new ServiceException("素材标题不能为空");
        }
        if (material.getMaterialType() == null) {
            throw new ServiceException("素材类型不能为空");
        }
        if (material.getSortOrder() != null && material.getSortOrder() < 0) {
            throw new ServiceException("排序值不能小于0");
        }
        if (StringUtils.isNotEmpty(material.getCategoryName()) && !MATERIAL_CATEGORIES.contains(material.getCategoryName())) {
            throw new ServiceException("素材分类仅支持新品上市或门店活动");
        }
        if (material.getFileSize() != null && material.getFileSize() < 0) {
            throw new ServiceException("文件大小不能小于0");
        }
        if (material.getVideoDuration() != null && material.getVideoDuration() < 0) {
            throw new ServiceException("视频时长不能小于0");
        }
        validatePublishWindow(material.getPublishStartTime(), material.getPublishEndTime());
        // 不同素材类型关注的核心内容不同，这里按类型拆分校验，避免一个巨型 if 块难以维护。
        switch (material.getMaterialType()) {
            case POSTER -> validatePosterMaterial(material);
            case VIDEO -> validateVideoMaterial(material);
            case ARTICLE -> validateArticleMaterial(material);
            default -> throw new ServiceException("素材类型不支持");
        }
        boolean allowShare = isAllowed(material.getAllowShare());
        if (allowShare && StringUtils.isEmpty(material.getShareTitle())) {
            throw new ServiceException("允许分享时，分享标题不能为空");
        }
        if (allowShare && StringUtils.isEmpty(material.getShareText())) {
            throw new ServiceException("允许分享时，统一推广话术不能为空");
        }
        if (StringUtils.isEmpty(material.getComplianceNotice())) {
            throw new ServiceException("合规提示不能为空");
        }
        // 一旦文案里出现价格敏感词或金额表达，就必须强制补价格口径，防止外发素材口径失控。
        if (hasPriceRisk(material) && StringUtils.isEmpty(material.getPricePolicy())) {
            throw new ServiceException("素材文案涉及价格表述时，必须填写统一价格口径");
        }
    }

    private void validatePosterMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getCoverUrl())) {
            throw new ServiceException("海报封面图不能为空");
        }
        if (StringUtils.isEmpty(material.getContentUrl())) {
            throw new ServiceException("海报原图不能为空");
        }
    }

    private void validateVideoMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getCoverUrl())) {
            throw new ServiceException("短视频封面图不能为空");
        }
        if (StringUtils.isEmpty(material.getContentUrl())) {
            throw new ServiceException("短视频文件不能为空");
        }
    }

    private void validateArticleMaterial(DistMaterial material) {
        if (StringUtils.isEmpty(material.getContentText())) {
            throw new ServiceException("推广文案正文不能为空");
        }
    }

    private void validatePublishWindow(LocalDateTime publishStartTime, LocalDateTime publishEndTime) {
        if (publishStartTime != null && publishEndTime != null && publishStartTime.isAfter(publishEndTime)) {
            throw new ServiceException("上架开始时间不能晚于结束时间");
        }
    }

    /**
     * 价格风险识别既看关键词，也看显式金额，尽量把运营文案中的价格表达提前拦住。
     */
    private boolean hasPriceRisk(DistMaterial material) {
        String mergedText = String.join(" ",
            defaultString(material.getTitle()),
            defaultString(material.getSubTitle()),
            defaultString(material.getContentText()),
            defaultString(material.getShareTitle()),
            defaultString(material.getShareDesc()),
            defaultString(material.getShareText()));
        return mergedText.contains("价格")
            || mergedText.contains("底价")
            || mergedText.contains("优惠")
            || mergedText.contains("补贴")
            || mergedText.contains("返现")
            || mergedText.contains("直降")
            || mergedText.contains("立减")
            || mergedText.contains("裸车价")
            || mergedText.contains("到手价")
            || PRICE_PATTERN.matcher(mergedText).find();
    }

    private boolean isAllowed(CommonPowerStatus status) {
        return Objects.equals(CommonPowerStatus.ENABLED.getCode(), status == null ? null : status.getCode());
    }

}
