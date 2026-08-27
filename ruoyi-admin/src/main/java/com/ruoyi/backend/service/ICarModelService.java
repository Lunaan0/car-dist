package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarModel;
import com.ruoyi.backend.entity.dto.CarModelAdminSaveDTO;
import com.ruoyi.backend.entity.dto.CarModelAdminQueryDTO;
import com.ruoyi.backend.entity.vo.CarModelAdminVo;
import com.ruoyi.backend.entity.vo.CarModelDetailVo;
import com.ruoyi.backend.entity.vo.CarModelVo;

/**
 * 车型主数据服务。
 *
 * <p>区分 App 公开查询与管理端维护：前者只返回上架车型及其配置快照，后者负责主数据校验和维护。
 * 价格字段均以分为单位，调用方不得将其作为已包含税费、保险或金融成本的落地价。</p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface ICarModelService extends IService<CarModel> {

    /**
     * 查询单个车型及其全部可选配置。
     *
     * @param id 车型主键
     * @return 车型详情；车型不存在时返回 {@code null}
     */
    CarModelDetailVo getInfoById(Long id);

    /**
     * 查询 App 车型列表，并按车源状态过滤。
     *
     * @param statusCode 车源状态编码；为空时不附加状态过滤
     * @return 可展示的车型摘要列表
     */
    IPage<CarModelVo> getList(Integer statusCode, Integer pageNum, Integer pageSize);

    /** 按指定门店的可售实车库存过滤 App 车型列表。 */
    IPage<CarModelVo> getList(Integer statusCode, Integer pageNum, Integer pageSize, Long storeId);

    /**
     * 分页查询管理端车型主数据。
     *
     * @param queryDTO 关键字、品牌、车型类别、状态及分页条件
     * @return 含配置数量及价格范围的管理端分页数据
     */
    IPage<CarModelAdminVo> listAdminPage(CarModelAdminQueryDTO queryDTO);

    /**
     * 分页查询已有车型品牌名称，用于管理端车型表单的品牌候选项。
     *
     * <p>品牌仍然是车型主数据上的文本字段，不单独建立品牌主表；该接口只返回数据库中已录入的非空品牌原始值。
     * 前端可以把这些原始字符串渲染为下拉选项，同时继续允许运营人员手动输入新品牌。</p>
     *
     * @param keyword 品牌关键字；为空时按品牌名称分页返回全部已有品牌
     * @param pageNum 页码
     * @param pageSize 每页数量
     * @return 去重后的品牌名称分页数据
     */
    IPage<String> listDistinctBrands(String keyword, Integer pageNum, Integer pageSize);

    /**
     * 查询管理端编辑所需的车型实体。
     *
     * @param id 车型主键
     * @return 可直接回填管理端表单的车型原始字段；不存在时抛出业务异常
     */
    CarModelAdminVo getAdminInfoById(Long id);

    /**
     * 新增车型主数据，并填充默认启用状态和排序值。
     *
     * @param carModel 待新增车型
     */
    void addCarModel(CarModel carModel);

    void addCarModel(CarModelAdminSaveDTO saveDTO);

    /**
     * 修改已有车型主数据。
     *
     * @param carModel 含主键的完整车型信息
     */
    void editCarModel(CarModel carModel);

    void editCarModel(CarModelAdminSaveDTO saveDTO);

    /**
     * 删除车型；存在任一版本配置时拒绝删除，避免级联删除被库存或订单引用的数据。
     *
     * @param ids 待删除的车型主键数组
     */
    void removeCarModels(Long[] ids);

}
