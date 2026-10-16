package com.ruoyi.server.entity.vo;

import java.time.LocalDateTime;

import com.ruoyi.common.annotation.Excel;
import lombok.Data;

/** 营销素材管理导出行，使用管理端可读文案，避免导出数据库状态码和内部字段。 */
@Data
public class DistMaterialExportVO {

    @Excel(name = "素材ID", sort = 1)
    private Long id;

    @Excel(name = "素材标题", sort = 2, width = 30)
    private String title;

    @Excel(name = "类型", sort = 3)
    private String materialTypeText;

    @Excel(name = "分类", sort = 4)
    private String categoryName;

    @Excel(name = "专题", sort = 5)
    private String topicName;

    @Excel(name = "适用车型", sort = 6)
    private String applicableModel;

    @Excel(name = "统一话术", sort = 7, width = 32)
    private String shareTitle;

    @Excel(name = "统一推广话术", sort = 8, width = 48)
    private String shareText;

    @Excel(name = "审核状态", sort = 9)
    private String auditStatusText;

    @Excel(name = "上架状态", sort = 10)
    private String statusText;

    @Excel(name = "上架开始时间", sort = 11, width = 22, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishStartTime;

    @Excel(name = "上架结束时间", sort = 12, width = 22, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime publishEndTime;

    @Excel(name = "允许预览", sort = 13)
    private String allowPreviewText;

    @Excel(name = "允许保存", sort = 14)
    private String allowSaveText;

    @Excel(name = "允许分享", sort = 15)
    private String allowShareText;
}
