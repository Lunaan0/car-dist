package com.ruoyi.server.entity.vo;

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

    /** 是否存在直属下级；懒加载模式下即使 children 尚未返回也用于显示展开箭头。 */
    private Boolean hasChildren;

    /** Element UI 懒加载树使用的叶子标识。 */
    private Boolean leaf;

    /** children 是否已经从后端加载完成。 */
    private Boolean childrenLoaded;

    /** true 表示仅用于补齐组织树视觉层级的临时节点，不对应真实账号。 */
    private Boolean placeholder;

    /** 临时节点所代表的缺失代理类型：province_agent/city_agent/district_agent。 */
    private String placeholderType;

    /** 虚拟节点的原始状态，当前为 company_missing，前端据此决定展示文案。 */
    private String state;

    private String provinceName;

    private String cityName;

    private String districtName;

    private List<DistUserTreeNodeVO> children = new ArrayList<>();
}
