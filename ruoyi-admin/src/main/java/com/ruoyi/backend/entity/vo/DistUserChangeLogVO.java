package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class DistUserChangeLogVO {

    private Long id;

    private Long userId;

    private String username;

    private String realName;

    private String phone;

    private Integer level;

    private String changeType;

    private String actionName;

    private String changeSummary;

    private String beforeSnapshot;

    private String afterSnapshot;

    private String operatorName;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
