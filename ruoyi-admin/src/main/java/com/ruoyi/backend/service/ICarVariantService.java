package com.ruoyi.backend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.backend.entity.domain.CarVariant;

import java.util.List;

/**
 * 车型套餐配置服务。
 *
 * <p>套餐定义车型可售版本、指导价格和特性。订单创建时应将套餐价格和关键配置固化到订单快照，
 * 不能依赖本服务返回的当前套餐价格回填历史订单。</p>
 *
 * @author author
 * @since 2026-06-30
 */
public interface ICarVariantService extends IService<CarVariant> {

    /** @param modelId 车型主键 @return 按业务排序的套餐配置列表 */
    List<CarVariant> listByModelId(Long modelId);

    /** @param carVariant 待新增套餐；实现负责校验默认套餐和车型归属约束 */
    void addCarVariant(CarVariant carVariant);

    /** @param carVariant 含主键的待修改套餐 */
    void editCarVariant(CarVariant carVariant);

    /** @param ids 待删除套餐主键数组；存在订单或库存依赖时应拒绝删除 */
    void removeCarVariants(Long[] ids);
}
