package com.ruoyi.server.entity.vo;

import java.time.LocalDateTime;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

/** 分销门店管理列表导出行，只包含管理页面可见且便于阅读的字段。 */
@Data
public class DistStoreManageExportVO {

    @Excel(name = "门店ID", sort = 1)
    private Long id;

    @Excel(name = "门店名称", sort = 2)
    private String storeName;

    @Excel(name = "门店管理员", sort = 3)
    private String managerName;

    @Excel(name = "管理员手机号", sort = 4)
    private String managerPhone;

    @Excel(name = "推广来源", sort = 5, width = 32)
    private String promotionSource;

    @Excel(name = "门店地址", sort = 6, width = 32)
    private String location;

    @Excel(name = "资格区域", sort = 7, width = 24)
    private String qualificationRegion;

    @Excel(name = "合同状态", sort = 8)
    private String contractStatus;

    @Excel(name = "签约证明", sort = 9)
    private String contractProofCount;

    @Excel(name = "签约时间", sort = 10, width = 22, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signedTime;

    @Excel(name = "门店状态", sort = 11)
    private String statusText;
}
