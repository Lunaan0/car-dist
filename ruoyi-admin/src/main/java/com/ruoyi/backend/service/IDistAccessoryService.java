package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.DistAccessory;
import com.ruoyi.backend.entity.dto.DistAccessoryAdminSaveDTO;
import com.ruoyi.backend.entity.dto.DistAccessoryPageDTO;
import com.ruoyi.backend.entity.vo.DistAccessoryManageVO;

import java.util.List;

/**
 * 配件商品目录服务。
 *
 * <p>该服务维护可售配件当前主数据。配件下单后，订单项应保存名称、单价等交易快照，
 * 后续目录编辑、上架或下架不应改变已下单的交易事实。</p>
 */
public interface IDistAccessoryService extends IService<DistAccessory> {

    /** @param pageDTO 管理端查询和分页条件 @return 配件目录分页数据 */
    IPage<DistAccessory> listPage(DistAccessoryPageDTO pageDTO);

    /** @return 后台白名单字段组成的配件分页数据 */
    IPage<DistAccessoryManageVO> listManagePage(DistAccessoryPageDTO pageDTO);

    DistAccessoryManageVO getManageInfo(Long id);

    /**
     * 按管理端查询条件获取配件导出数据，筛选与列表页保持一致。
     *
     * @param pageDTO 管理端筛选条件，不参与分页
     * @return 满足筛选条件的全部配件商品
     */
    List<DistAccessory> listExportData(DistAccessoryPageDTO pageDTO);

    /** @param distAccessory 待新增配件 */
    void addDistAccessory(DistAccessory distAccessory);

    /** 管理端 DTO 的实体转换与分类校验在服务层完成。 */
    void addDistAccessory(DistAccessoryAdminSaveDTO saveDTO);

    /** @param distAccessory 含主键的待修改配件 */
    void editDistAccessory(DistAccessory distAccessory);

    /** 管理端 DTO 的实体转换与分类校验在服务层完成。 */
    void editDistAccessory(DistAccessoryAdminSaveDTO saveDTO);

    /** @param ids 待删除配件主键数组；有关联订单时应拒绝删除 */
    void removeDistAccessory(Long[] ids);
}
