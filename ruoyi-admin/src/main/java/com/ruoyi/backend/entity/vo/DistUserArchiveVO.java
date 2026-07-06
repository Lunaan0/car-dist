package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.List;

@Data
public class DistUserArchiveVO {

    private DistUserManageVO profile;

    private List<DistUserOptionVO> upline;

    private List<DistUserOptionVO> subordinates;

    private List<DistUserChangeLogVO> recentLogs;
}
