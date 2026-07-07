package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.annotation.Excel;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;

@Data
public class DistEquityGrantExportVO {

    @Excel(name = "发放单号")
    private String grantNo;

    @Excel(name = "批次号")
    private String batchNo;

    @Excel(name = "赠送主体")
    private String grantSubject;

    @Excel(name = "发放操作人")
    private String grantedBy;

    @Excel(name = "合作主体")
    private String targetName;

    @Excel(name = "账号")
    private String targetUsername;

    @Excel(name = "手机号")
    private String targetPhone;

    @Excel(name = "层级")
    private String targetLevelText;

    @Excel(name = "所属区域")
    private String regionText;

    @Excel(name = "所属门店")
    private String storeName;

    @Excel(name = "股权额度")
    private BigDecimal equityAmount;

    @Excel(name = "期权额度")
    private BigDecimal optionAmount;

    @Excel(name = "赠送份额")
    private BigDecimal shareQuantity;

    @Excel(name = "生效日期", width = 18, dateFormat = "yyyy-MM-dd")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;

    @Excel(name = "锁定期(月)")
    private Integer lockMonths;

    @Excel(name = "解锁日期", width = 18, dateFormat = "yyyy-MM-dd")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate unlockDate;

    @Excel(name = "兑付条件")
    private String payoutCondition;

    @Excel(name = "状态")
    private String grantStatusText;

    @Excel(name = "补充说明")
    private String supplementaryRemark;

    @Excel(name = "备注")
    private String remark;

    @Excel(name = "创建时间", width = 22, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
