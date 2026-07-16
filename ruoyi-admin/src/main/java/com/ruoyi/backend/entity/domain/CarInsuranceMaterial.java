package com.ruoyi.backend.entity.domain;
import com.baomidou.mybatisplus.annotation.*;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
/** 保单归档材料只保存对象键，实际访问仍由存储服务签名授权。 */
@Data @EqualsAndHashCode(callSuper = true) @TableName("car_insurance_material")
public class CarInsuranceMaterial extends BaseEntity { @TableId(value="id", type=IdType.AUTO) private Long id; private Long policyId; private String materialType; private String fileName; private String objectKey; }
