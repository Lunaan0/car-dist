package com.ruoyi.backend.entity.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 冻结业务快照的一个展示区块。
 *
 * <p>layout 仅为 descriptions 或 table。前端不再解释原始 JSON，直接按照此结构渲染。</p>
 */
@Data
public class ContractSnapshotSectionVO {
    private String title;
    private String layout;
    private List<ContractSnapshotFieldVO> fields = new ArrayList<>();
    private List<String> tableHeaders = new ArrayList<>();
    private List<List<String>> tableRows = new ArrayList<>();
}
