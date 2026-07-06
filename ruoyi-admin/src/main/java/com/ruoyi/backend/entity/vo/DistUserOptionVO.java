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

    private Boolean status;
}
