package com.ruoyi.server.support;

import com.ruoyi.server.service.ContractSnapshotPresentationService;
import com.ruoyi.server.utils.ContractDisplayText;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.ruoyi.server.entity.domain.DistContractSignRecord;
import com.ruoyi.server.entity.vo.ContractSnapshotSectionVO;
import com.ruoyi.server.entity.vo.ContractSnapshotViewVO;
import com.ruoyi.common.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 以冻结合同快照渲染本地模拟 PDF，禁止读取会被后续业务修改的实时数据。 */
@Component
@RequiredArgsConstructor
public class ContractPdfRenderer {
    private static final Logger log = LoggerFactory.getLogger(ContractPdfRenderer.class);
    public static final String RENDER_VERSION = "simulation-v2";
    private static final String FONT_RESOURCE = "fonts/NotoSansSC-Regular.ttf";
    private static final String FONT_FAMILY = "Noto Sans CJK SC";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ContractSnapshotPresentationService contractSnapshotPresentationService;

    /**
     * 部署环境可通过 dist.contract.pdf.font-path 指定一个可读的 TrueType 中文字体。
     * 应用内资源优先，配置路径和常见系统路径仅作为缺少内置资源时的兼容兜底。
     */
    @Value("${dist.contract.pdf.font-path:}")
    private String configuredFontPath;

    public byte[] renderSimulation(DistContractSignRecord record, LocalDateTime signedAt) {
        FontFile fontFile = null;
        try (ByteArrayOutputStream rendered = new ByteArrayOutputStream()) {
            fontFile = copyBundledFont();
            PdfRendererBuilder builder = new PdfRendererBuilder();
            // 禁止子集化：PDFBox 需要完整 ToUnicode 映射，后台检索和归档核验才能正确提取中文与合同编号。
            builder.useFastMode();
            builder.useFont(fontFile.path().toFile(), FONT_FAMILY, 400, FontStyle.NORMAL, false);
            builder.withHtmlContent(buildHtml(record, signedAt), null);
            builder.toStream(rendered);
            builder.run();
            return rendered.toByteArray();
        } catch (Exception exception) {
            log.error("生成模拟合同 PDF 失败，合同记录 id={}，合同编号={}",
                record == null ? null : record.getId(), record == null ? null : record.getContractNo(), exception);
            throw new ServiceException("生成模拟合同 PDF 失败").setDetailMessage(rootCauseMessage(exception));
        } finally {
            if (fontFile != null && fontFile.temporary()) {
                try {
                    Files.deleteIfExists(fontFile.path());
                } catch (Exception ignored) {
                    // 临时字体文件无法删除不影响已生成的归档；系统临时目录会负责后续清理。
                }
            }
        }
    }

    private FontFile copyBundledFont() throws Exception {
        // OpenHTMLtoPDF/PDFBox 仅可靠嵌入 TrueType 轮廓；不能使用 CFF OpenType 字体文件。
        ClassPathResource resource = new ClassPathResource(FONT_RESOURCE);
        if (resource.exists()) {
            Path target = Files.createTempFile("ruoyi-contract-font-", ".ttf");
            try (InputStream input = resource.getInputStream()) {
                Files.copy(input, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return new FontFile(target, true);
        }

        for (Path candidate : fallbackFontCandidates()) {
            if (Files.isRegularFile(candidate) && Files.isReadable(candidate) && Files.size(candidate) > 0) {
                return new FontFile(candidate, false);
            }
        }
        throw new IllegalStateException("合同 PDF 中文字体资源缺失：" + FONT_RESOURCE
            + "；请配置 dist.contract.pdf.font-path 指向可读的 TrueType(.ttf) 字体文件");
    }

    private List<Path> fallbackFontCandidates() {
        List<Path> candidates = new ArrayList<>();
        if (configuredFontPath != null && !configuredFontPath.isBlank()) {
            candidates.add(Path.of(configuredFontPath.trim()));
        }
        String systemFontPath = System.getProperty("dist.contract.pdf.font-path", "");
        if (!systemFontPath.isBlank()) {
            candidates.add(Path.of(systemFontPath.trim()));
        }
        String windowsDir = System.getenv("WINDIR");
        if (windowsDir != null && !windowsDir.isBlank()) {
            candidates.add(Path.of(windowsDir, "Fonts", "simhei.ttf"));
            candidates.add(Path.of(windowsDir, "Fonts", "NotoSansSC-VF.ttf"));
        }
        candidates.add(Path.of("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttf"));
        candidates.add(Path.of("/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttf"));
        candidates.add(Path.of(System.getProperty("java.home"), "lib", "fonts", "NotoSansCJK-Regular.ttf"));
        return candidates;
    }

    private String rootCauseMessage(Exception exception) {
        Throwable root = exception;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return message == null || message.isBlank() ? root.getClass().getSimpleName() : message;
    }

    private record FontFile(Path path, boolean temporary) {
    }

    private String buildHtml(DistContractSignRecord record, LocalDateTime signedAt) {
        String templateTitle = templateTitle(record);
        String templateClause = templateClause(record);
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'/><style>"
            + "@page { size: A4; margin: 20mm 15mm 18mm; @bottom-center { content: '第 ' counter(page) ' 页 / 共 ' counter(pages) ' 页'; font-size: 9pt; color: #64748b; } }"
            + "body{font-family:'Noto Sans CJK SC';font-size:10.5pt;line-height:1.7;color:#172033;}"
            + "h1{font-size:20pt;text-align:center;margin:0 0 6mm;} h2{font-size:13pt;margin:7mm 0 3mm;border-left:3px solid #2563eb;padding-left:8px;} h3{font-size:11pt;margin:5mm 0 2mm;color:#334155;}"
            + ".meta{color:#475569;text-align:center;margin-bottom:8mm}.notice{border:1px solid #f59e0b;background:#fffbeb;padding:8px 10px;color:#92400e;font-weight:bold;}"
            + "table{width:100%;border-collapse:collapse;margin:3mm 0 5mm;}th,td{border:1px solid #cbd5e1;padding:6px 8px;vertical-align:top;word-wrap:break-word;}th{width:31%;background:#f8fafc;text-align:left;color:#334155;}"
            + ".contract-no{font-family:Courier;font-size:10pt;}.watermark{position:fixed;top:42%;left:7%;width:86%;transform:rotate(-28deg);font-size:34pt;font-weight:bold;color:#f7caca;text-align:center;}"
            + ".clause{margin:3mm 0;text-indent:2em;}.sign{margin-top:11mm;display:block;text-align:right;color:#475569;}"
            + "</style></head><body><div class='watermark'>仅供测试 无法律效力</div>"
            + "<h1>" + escape(templateTitle) + "</h1><div class='meta'>合同编号：<span class='contract-no'>" + escape(record.getContractNo()) + "</span>"
            + "　 模板版本：" + escape(RENDER_VERSION) + "</div>"
            // 固定定位的水印在部分 PDF 渲染器中不会进入可检索文本层，因此在正文提示中重复声明测试属性。
            // 这既保证下载者无需依赖水印也能识别文件用途，又让归档检索与自动核验稳定识别“仅供测试”。
            + "<div class='notice'>本文件仅供测试，由本地模拟签署流程生成，仅用于系统联调、展示和下载验证，不构成有效电子签名或法律合同。</div>"
            + "<h2>合同主体</h2><table><tr><th>合同类型</th><td>" + escape(ContractDisplayText.contractType(record.getContractType()))
            + "</td></tr><tr><th>合同标题</th><td>" + escape(record.getContractTitle())
            + "</td></tr><tr><th>甲方</th><td>" + escape(record.getPartyAName())
            + "</td></tr><tr><th>乙方</th><td>" + escape(record.getPartyBName())
            + "</td></tr><tr><th>签署人</th><td>" + escape(record.getSignerName())
            + "</td></tr></table>"
            + "<h2>业务快照</h2>" + snapshotHtml(record)
            + "<h2>模拟条款</h2><p class='clause'>" + escape(templateClause) + "</p><p class='clause'>双方确认本页所载业务快照仅用于验证合同流程、归档和下载功能。正式合同应以企宗电子签完成的签署文件及其证据链为准。</p>"
            + "<p class='clause'>系统不会使用本文件代替真实签约、身份认证、意愿确认或印章授权。上线正式电子签服务后，新创建合同将按照配置的签署提供方发起流程。</p>"
            + "<span class='sign'>模拟签署时间：" + escape(DATE_TIME.format(signedAt)) + "</span></body></html>";
    }

    private String snapshotHtml(DistContractSignRecord record) {
        ContractSnapshotViewVO snapshot = contractSnapshotPresentationService.present(record);
        if (!"normal".equals(snapshot.getParseStatus())) {
            return "<p>" + escape(snapshot.getMessage()) + "</p>";
        }
        StringBuilder html = new StringBuilder();
        for (ContractSnapshotSectionVO section : snapshot.getSections()) {
            html.append("<h3>").append(escape(section.getTitle())).append("</h3><table>");
            if ("table".equals(section.getLayout())) {
                html.append("<tr>");
                for (String header : section.getTableHeaders()) {
                    html.append("<th>").append(escape(header)).append("</th>");
                }
                html.append("</tr>");
                for (java.util.List<String> row : section.getTableRows()) {
                    html.append("<tr>");
                    for (String value : row) {
                        html.append("<td>").append(escape(value)).append("</td>");
                    }
                    html.append("</tr>");
                }
            } else {
                for (com.ruoyi.server.entity.vo.ContractSnapshotFieldVO field : section.getFields()) {
                    html.append("<tr><th>").append(escape(field.getLabel())).append("</th><td>")
                        .append(escape(field.getValue())).append("</td></tr>");
                }
            }
            html.append("</table>");
        }
        return html.toString();
    }

    /** 五类合同使用各自的稳定模板标识和测试条款，字段仍只来自合同创建时冻结的快照。 */
    private String templateTitle(DistContractSignRecord record) {
        if (record.getContractType() == null) return "模拟电子合同";
        return switch (record.getContractType()) {
            case CAR_PURCHASE -> "模拟购车合同";
            case DISTRIBUTOR_AUTHORIZATION -> "模拟分销商授权及转介绍奖励合同";
            case MARKETING_MANAGER -> "模拟营销经理合作协议";
            case STORE_COOPERATION -> "模拟城市标准门店合作服务协议";
            case AREA_AUTHORIZATION -> "模拟区域授权书";
            case REGION_OPERATION, PROVINCE_OPERATION, CITY_OPERATION, DISTRICT_OPERATION -> "模拟区域运营协议";
        };
    }

    private String templateClause(DistContractSignRecord record) {
        if (record.getContractType() == null) return "本模拟合同不产生任何权利义务。";
        return switch (record.getContractType()) {
            case CAR_PURCHASE -> "本模拟购车合同仅验证订单快照的展示效果，不确认车辆买卖关系。";
            case DISTRIBUTOR_AUTHORIZATION -> "本模拟分销授权合同仅验证合同闭环，不开放推广或收益权益。";
            case MARKETING_MANAGER -> "本模拟协议仅验证营销经理资格流程，不建立劳动或合作关系。";
            case STORE_COOPERATION -> "本模拟协议仅验证门店资料归档，不授权门店开展经营活动。";
            case AREA_AUTHORIZATION -> "本模拟授权书仅验证区域资格流程，不授予任何区域经营权。";
            case REGION_OPERATION, PROVINCE_OPERATION, CITY_OPERATION, DISTRICT_OPERATION -> "本模拟运营协议仅验证代理开通流程，不产生代理资格或经营授权。";
        };
    }

    private String escape(String value) {
        if (value == null) {
            return "-";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }

}
