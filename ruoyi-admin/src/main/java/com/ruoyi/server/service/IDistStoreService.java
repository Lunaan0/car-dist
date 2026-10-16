package com.ruoyi.server.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.server.entity.domain.DistStore;
import com.ruoyi.server.entity.dto.DistStoreContractProofUpdateDTO;
import com.ruoyi.server.entity.dto.DistStoreContractProofAppendDTO;
import com.ruoyi.server.entity.dto.DistStoreRegionUpdateDTO;
import com.ruoyi.server.entity.vo.DistStoreManageVo;
import com.ruoyi.server.entity.vo.DistStoreManageExportVO;
import com.ruoyi.server.entity.vo.DistStoreDetailVO;
import com.ruoyi.server.entity.vo.DistStoreOptionVO;

import java.util.List;

/**
 * 分销门店主数据服务。
 *
 * <p>门店是车辆提车、员工归属和部分订单数据范围的共同维度。删除门店前必须由实现校验成员、订单或
 * 其他依赖，防止产生失去归属的业务记录。</p>
 */
public interface IDistStoreService extends IService<DistStore> {

    /** @return 按名称、状态和签约状态筛选的管理端门店分页数据 */
    IPage<DistStoreManageVo> listPage(Integer pageNum, Integer pageSize, String storeName, String status, String contractStatus);

    /** @return 按管理端筛选条件和数据权限范围查询的完整导出数据 */
    List<DistStoreManageExportVO> listExportData(String storeName, String status, String contractStatus);

    /**
     * 补传或替换合作合同证明。推荐关系、账号绑定、正式签约状态等系统字段不通过门店管理接口修改。
     */
    void updateContractProof(DistStoreContractProofUpdateDTO dto);

    /** 已签约门店追加证明附件；追加内容沿用原签约状态，不进入审核队列。 */
    void appendContractProof(Long id, DistStoreContractProofAppendDTO dto);

    /** 补录门店结构化行政区域，保存后资格聚合实时生效。 */
    void updateRegion(Long id, DistStoreRegionUpdateDTO dto);

    /** @param ids 待删除门店主键数组；有关联业务数据时拒绝删除 */
    void removeDistStore(Long[] ids);

    /** @return 全部门店；调用方负责按自身数据范围进一步过滤 */
    List<DistStore> getAll();

    /** @return 当前数据范围内启用门店的精简下拉选项 */
    List<DistStoreOptionVO> listOptions();

    /**
     * 查询全国可对外展示的售车门店。
     * 售车门店口径为状态正常，不应用后台人员的数据权限范围。
     */
    List<DistStore> listNationalSalesStores();

    /** @param id 门店主键 @return 管理端编辑所需门店实体 */
    DistStoreDetailVO getManageInfo(Long id);
}
