package com.ruoyi.backend.entity.vo;

import lombok.Data;

/**
 * 保单资料展示对象。
 *
 * <p>资料保存在 car_insurance_policy.material_json 中，不存在独立资料表，
 * 因此该类只承担 JSON 反序列化后的接口返回，不使用任何 MyBatis 注解。</p>
 */
@Data
public class InsuranceMaterialVO {

    private String materialType;

    private String fileName;

    private String objectKey;
}
