package com.ruoyi.backend.entity.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class DistUserManageVO {

    private Long id;

    private String username;

    private String realName;

    private String phone;

    private String email;

    private String idCardNo;

    private String avatar;

    private String roleType;

    private Integer level;

    private Long parentId;

    private String parentName;

    /** 区域代理组织挂载状态，供后台明确展示暂挂和待重绑原因。 */
    private String parentBindingStatus;

    private String parentBindingSource;

    private Long parentAgentId;

    private String parentAgentName;

    private Boolean fallback;

    private Boolean pendingRebind;

    private Boolean manualReviewRequired;

    private Long storeId;

    private String storeName;

    private Long companyId;

    private String companyName;

    private String companyType;

    private Boolean isStoreEmployee;

    private Boolean status;

    private String jobStatus;

    private String provinceName;

    private String cityName;

    private String districtName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastTransferTime;

    private Long sysUserId;

    private String remark;

    private Long subordinateCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
