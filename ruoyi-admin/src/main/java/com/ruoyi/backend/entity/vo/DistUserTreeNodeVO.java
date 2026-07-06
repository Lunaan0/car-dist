package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DistUserTreeNodeVO {

    private Long id;

    private String label;

    private String username;

    private String realName;

    private String phone;

    private String roleType;

    private Integer level;

    private Boolean status;

    private String jobStatus;

    private Integer childrenCount;

    private List<DistUserTreeNodeVO> children = new ArrayList<>();
}
