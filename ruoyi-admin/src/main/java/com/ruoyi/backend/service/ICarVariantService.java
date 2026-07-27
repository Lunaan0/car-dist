package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarVariant;
import com.ruoyi.backend.entity.dto.CarVariantAdminSaveDTO;
import com.ruoyi.backend.entity.vo.CarVariantAdminVo;

import java.util.List;

/**
 * 车型版本配置服务。
 *
 * <p>版本配置定义车辆的可售版本、指导价格和特性。订单创建时应将版本价格和关键配置固化到订单快照，
 * 不能依赖本服务返回的当前版本价格回填历史订单。</p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface ICarVariantService extends IService<CarVariant> {

    /** @param modelId 车型主键 @return 按业务排序的版本配置列表 */
    List<CarVariant> listByModelId(Long modelId);

    List<CarVariantAdminVo> listAdminByModelId(Long modelId);

    /** @param carVariant 待新增版本；实现负责校验默认版本和车型归属约束 */
    void addCarVariant(CarVariant carVariant);

    void addCarVariant(CarVariantAdminSaveDTO saveDTO);

    /** @param carVariant 含主键的待修改版本 */
    void editCarVariant(CarVariant carVariant);

    void editCarVariant(CarVariantAdminSaveDTO saveDTO);

    /** @param ids 待删除版本主键数组；存在订单或库存依赖时应拒绝删除 */
    void removeCarVariants(Long[] ids);
}
