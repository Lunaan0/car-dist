package com.ruoyi.backend.entity.vo;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "App 商城配件分页结果")
public class MallAccessoryPageVO {

    @Schema(description = "总记录数", example = "28")
    private Long total;

    @Schema(description = "总页数", example = "3")
    private Long pages;

    @Schema(description = "当前页码", example = "1")
    private Long current;

    @Schema(description = "每页条数", example = "10")
    private Long size;

    @ArraySchema(schema = @Schema(description = "配件商品记录", implementation = MallAccessoryVo.class))
    private List<MallAccessoryVo> records;
}
