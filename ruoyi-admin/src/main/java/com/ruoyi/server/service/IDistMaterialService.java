package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.entity.domain.DistMaterial;
import com.ruoyi.server.entity.dto.DistMaterialAdminSaveDTO;
import com.ruoyi.server.entity.dto.DistMaterialAuditDTO;
import com.ruoyi.server.entity.dto.DistMaterialOfflineDTO;
import com.ruoyi.server.entity.dto.DistMaterialPageDTO;
import com.ruoyi.server.entity.dto.DistMaterialPublishDTO;
import com.ruoyi.server.entity.vo.DistMaterialFormOptionsVO;
import com.ruoyi.server.entity.vo.DistMaterialManageVO;
import com.ruoyi.server.entity.vo.DistMaterialExportVO;

import java.util.List;

/**
 * 运营素材全生命周期服务。
 *
 * <p>素材维护、审核、发布和下线遵循后台状态流转；App 查询只能读取已发布且在有效范围内的素材。
 * 管理端查询与 App 查询必须使用不同入口，避免未审核素材外泄。</p>
 */
public interface IDistMaterialService extends IService<DistMaterial> {

    /** @param pageDTO 管理端筛选与分页条件 @return 管理端素材分页数据 */
    IPage<DistMaterialManageVO> listPage(DistMaterialPageDTO pageDTO);

    DistMaterialManageVO getManageInfo(Long id);

    /** @param pageDTO 管理端筛选条件 @return 用于导出等非分页场景的素材集合 */
    List<DistMaterial> listByQuery(DistMaterialPageDTO pageDTO);

    /** @param pageDTO 管理端筛选条件 @return 带有可读列和状态文案的素材导出行 */
    List<DistMaterialExportVO> listExportData(DistMaterialPageDTO pageDTO);

    /** @param material 待创建素材 */
    void addMaterial(DistMaterial material);

    /** 管理端 DTO 的实体转换与枚举校验在服务层完成。 */
    void addMaterial(DistMaterialAdminSaveDTO saveDTO);

    /** @param material 含主键的待修改素材 */
    void editMaterial(DistMaterial material);

    /** 管理端 DTO 的实体转换与枚举校验在服务层完成。 */
    void editMaterial(DistMaterialAdminSaveDTO saveDTO);

    /** @param ids 待删除素材主键数组 */
    void removeMaterial(Long[] ids);

    /** @param auditDTO 审核结果及审核意见 */
    void auditMaterial(DistMaterialAuditDTO auditDTO);

    /** @param publishDTO 发布参数；仅审核通过的素材可发布 */
    void publishMaterial(DistMaterialPublishDTO publishDTO);

    /** @param offlineDTO 下线原因及素材主键 */
    void offlineMaterial(DistMaterialOfflineDTO offlineDTO);

    /** @param pageDTO App 端筛选与分页条件 @return 仅包含已发布素材的分页数据 */
    IPage<DistMaterial> listAppPage(DistMaterialPageDTO pageDTO);

    /**
     * App 端筛选项数据源，仅查询已发布且仍在有效期内素材的专题、特质字段。
     * 不读取正文、原文件地址等大字段，避免筛选下拉框触发全量素材内容查询。
     */
    List<DistMaterial> listAppFilterSource(DistMaterialPageDTO pageDTO);

    /** @return 管理端录入素材时使用的车型候选项 */
    DistMaterialFormOptionsVO listFormOptions();

    /** @param id 素材主键 @return 已发布素材详情；不可展示时抛出业务异常 */
    DistMaterial getAppDetail(Long id);
}
