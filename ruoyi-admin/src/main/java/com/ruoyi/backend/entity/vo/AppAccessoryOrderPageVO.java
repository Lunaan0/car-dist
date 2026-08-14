package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * App 车主端配件订单分页结果。
 *
 * <p>订单明细只随当前页返回，避免订单历史较多时一次读取全部订单及其商品快照。</p>
 */
@Data
@Schema(description = "App 车主端配件订单分页结果")
public class AppAccessoryOrderPageVO {

    @Schema(description = "符合筛选条件的订单总数", example = "28")
    private Long total;

    @Schema(description = "总页数", example = "2")
    private Long pages;

    @Schema(description = "当前页码", example = "1")
    private Long current;

    @Schema(description = "每页条数", example = "20")
    private Long size;

    @ArraySchema(schema = @Schema(description = "当前页配件订单", implementation = AppAccessoryOrderVO.class))
    private List<AppAccessoryOrderVO> records;
}
