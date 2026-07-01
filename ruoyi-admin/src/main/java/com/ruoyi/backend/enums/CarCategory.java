package com.ruoyi.backend.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

/**
 * @author Liuwl
 * @since 2026/6/30
 */
@Getter
public enum CarCategory {
    SEDAN("轿车"),
    SUV("SUV"),
    MPV("MPV"),
    COUPE(" Coupe"),
    HATCHBACK(" 轿车"),
    CONVERTIBLE("敞篷车"),
    PICKUP("皮卡"),
    CROSSOVER("跨界车"),
    MINIVAN("小型SUV"),
    LIMOUSINE("商务车"),
    ALL_TERRAIN("越野车"),
    ELECTRIC("电动车"),
    HYBRID("混合车"),
    OTHER("其他");
    @JsonValue
    @EnumValue
    private final String name;
    CarCategory(String name) {
        this.name = name;
    }

    public static CarCategory getByName(String name) {
        for (CarCategory value : values()) {
            if (value.name.equals(name)) {
                return value;
            }
        }
        return null;
    }
}
