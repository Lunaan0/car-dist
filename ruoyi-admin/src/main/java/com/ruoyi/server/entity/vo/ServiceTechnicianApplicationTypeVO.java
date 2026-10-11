package com.ruoyi.server.entity.vo;

import lombok.Data;

import java.util.List;

/** App 技师申请可选分组及其对应的标准技能编码。 */
@Data
public class ServiceTechnicianApplicationTypeVO {
    private String code;
    private String typeName;
    private String serviceDomain;
    private List<String> skillCodes;
}
