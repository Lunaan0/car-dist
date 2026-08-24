package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 一车一档中的一个固定资料类别。 */
@Data
public class VehicleArchiveCategoryVO {
    private String code;
    private String name;
    private boolean customerVisible;
    private String status;
    private List<VehicleArchiveFileVO> files = new ArrayList<>();
}
