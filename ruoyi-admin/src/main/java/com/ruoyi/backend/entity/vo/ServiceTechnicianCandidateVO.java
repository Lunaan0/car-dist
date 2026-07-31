package com.ruoyi.backend.entity.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 派单候选项只返回后台选择器实际使用的标识、姓名和电话。 */
@Data
@AllArgsConstructor
public class ServiceTechnicianCandidateVO {

    private Long id;
    private String name;
    private String phone;
}
