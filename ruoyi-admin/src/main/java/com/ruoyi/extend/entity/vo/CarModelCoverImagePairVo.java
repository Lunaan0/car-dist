package com.ruoyi.extend.entity.vo;

import lombok.Data;

/** 车型封面裁剪图与私有原图的对象键。 */
@Data
public class CarModelCoverImagePairVo {

    /** App 使用的公开 16:9 展示图对象键。 */
    private String imagePath;

    /** 仅供后台重新裁剪使用的私有原图对象键。 */
    private String originalImagePath;
}
