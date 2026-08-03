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

    /** 上级选择后用于联动筛选其直属公司主体。 */
    private Long companyId;

    private Boolean status;
}
