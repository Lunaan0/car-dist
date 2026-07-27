package com.ruoyi.backend.controller.dist;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;

class AdminControllerLayeringTest {

    @Test
    void shouldKeepEntityMappingAndQueryConstructionOutOfControllers() throws IOException {
        List<Path> controllers = List.of(
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/DistServiceTechnicianController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/accessory/DistAccessoryController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/catalog/DistCarModelAdminController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/catalog/DistCarSalePackageController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/charging/DistChargingAdminController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/equity/DistEquityGrantController.java"),
            Path.of("src/main/java/com/ruoyi/backend/controller/dist/material/DistMaterialController.java")
        );

        for (Path controller : controllers) {
            String source = Files.readString(controller, StandardCharsets.UTF_8);
            assertFalse(source.contains("LambdaQueryWrapper"), controller + " 不应构造数据库查询");
            assertFalse(source.contains("BeanUtils.copyProperties"), controller + " 不应转换持久化实体");
            assertFalse(source.contains("buildExportVO"), controller + " 不应构造导出业务行");
            assertFalse(source.contains("private DistMaterial toEntity"), controller + " 不应保留素材实体映射");
            assertFalse(source.contains("private DistAccessory toEntity"), controller + " 不应保留配件实体映射");
        }
    }
}
