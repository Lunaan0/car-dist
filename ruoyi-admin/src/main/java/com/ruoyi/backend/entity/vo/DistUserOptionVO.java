package com.ruoyi.backend.entity.vo;

import lombok.Data;

@Data
public class DistUserOptionVO {

    private Long id;

    private String label;

    private String username;

    private String realName;

    private String phone;

    private Integer level;

    /**
     * 用户身份编码：owner（车主）、salesman（业务员）、store（门店）等。
     * 前端可据此进行分组展示，避免解析展示文案造成身份判断不准确。
     */
    private String roleType;

    /** 上级选择后用于联动筛选其直属公司主体。 */
    private Long companyId;

    private Boolean status;
}
