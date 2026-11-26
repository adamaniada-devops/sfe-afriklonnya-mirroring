/*
 * @Author: NIADA Adama
 * @Email: adama.niada.devops@gmail.com
 * @Date: 2026-10-01 12:52:14
 * @LastEditTime: 2026-10-01 13:02:31
 * @LastEditors: NIADA Adama
 * @Description: Génération PDF des rapports X/Z/A via openhtmltopdf.
 */
package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.ReportDataDTO.*;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
public class ReportPdfService {

    private static final String HEADER_BG = "#2161A8";
    private static final String LIGHT_BG  = "#EEF2F7";
    private static final String DARK_TEXT = "#282828";

    /**
     * Génère un PDF à partir des données formatées du rapport.
     *
     * @param data données du rapport
     * @return contenu binaire du PDF
     * @throws IOException si le rendu PDF échoue
     */
    public byte[] generatePdf(ReportDataDTO data) throws IOException {
        String html = buildHtml(data);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(html, null);
            builder.toStream(baos);
            builder.run();
            return baos.toByteArray();
        }
    }

    // ==================================================================
    // ========================= BUILD HTML =============================
    // ==================================================================

    private String buildHtml(ReportDataDTO data) {
        boolean compact = data.getTemplate() == PdfTemplate.COMPACT;
        boolean modern = data.getTemplate() == PdfTemplate.MODERN;
        String brandColor = validColor(data.getCompany() != null ? data.getCompany().getBrandColor() : null)
                ? data.getCompany().getBrandColor() : HEADER_BG;
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset='UTF-8'/>");
        sb.append("<style>").append(css(compact, modern, brandColor)).append("</style>");
        sb.append("</head><body>");

        sb.append(buildHeader(data, brandColor, modern));
        sb.append(buildPeriodBlock(data));

        if (data.getXzContent() != null) {
            sb.append(buildXZContent(data.getXzContent()));
        }
        if (data.getAContent() != null) {
            sb.append(buildAContent(data.getAContent()));
        }

        sb.append("<div class='footer'>Document généré automatiquement — ")
          .append(safe(data.getReportLabel()))
          .append("</div>");
        if (data.getCompany() != null && data.getCompany().getPdfFooter() != null
                && !data.getCompany().getPdfFooter().isBlank()) {
            sb.append("<div class='custom-footer'>").append(esc(data.getCompany().getPdfFooter())).append("</div>");
        }

        sb.append("</body></html>");
        return sb.toString();
    }

    private String css(boolean compact, boolean modern, String brandColor) {
        String headerColor = brandColor;
        String headerTextColor = contrastColor(headerColor);
        String pageMargins = compact ? "9mm 8mm" : "15mm 12mm";
        String bodyFontSize = compact ? "9px" : "10px";
        String headerMargin = compact ? "8px" : "12px";
        String periodMargin = compact ? "9px" : "14px";
        String cellPadding = compact ? "3px 4px" : "5px 6px";
        String totalsPadding = compact ? "5px" : "8px";
        String sectionMargin = compact ? "7px 0 4px 0" : "10px 0 6px 0";
        return ""
            + "@page { size: A4; margin: " + pageMargins + "; }"
            + "body { font-family: Helvetica, Arial, sans-serif; color: " + DARK_TEXT + "; font-size: " + bodyFontSize + "; }"
            + ".header { width: 100%; margin-bottom: " + headerMargin + "; }"
            + ".header td { vertical-align: top; }"
            + ".company-name { font-size: 16px; font-weight: bold; color: " + headerColor + "; }"
            + ".company-info { font-size: 9px; color: #555; }"
            + ".report-title { font-size: 14px; font-weight: bold; color: " + headerColor + "; text-align: right; }"
            + ".dgi { font-size: 9px; text-align: right; color: #444; }"
            + ".period-table { width: 100%; background: " + LIGHT_BG + "; margin-bottom: " + periodMargin + "; }"
            + ".period-table td { padding: " + (compact ? "4px" : "6px") + "; border: none; }"
            + ".period-label { font-size: 8px; color: #666; }"
            + ".period-value { font-size: 11px; font-weight: bold; }"
            + ".section-title { font-size: 12px; font-weight: bold; color: " + headerColor + "; margin: " + sectionMargin + "; }"
            + "table.data { width: 100%; border-collapse: collapse; margin-bottom: 12px; }"
            + "table.data th { background: " + headerColor + "; color: " + headerTextColor + "; padding: 6px; font-size: 9px; text-align: left; }"
            + "table.data td { padding: " + cellPadding + "; border: 0.5px solid #ccc; font-size: 9px; }"
            + "table.totals { width: 100%; border-collapse: collapse; margin-bottom: 12px; }"
            + "table.totals th { background: " + headerColor + "; color: " + headerTextColor + "; padding: 8px; font-size: 10px; }"
            + "table.totals td { background: " + LIGHT_BG + "; padding: " + totalsPadding + "; font-size: 11px; font-weight: bold; text-align: center; }"
            + "tr { page-break-inside: avoid; } thead { display: table-header-group; }"
            + ".warn { color: #C0392B; font-weight: bold; font-size: 10px; margin-top: 6px; }"
            + ".footer, .custom-footer { margin-top: 20px; text-align: center; font-size: 8px; color: #888; }"
            + ".custom-footer { margin-top: 6px; padding-top: 5px; border-top: 1px solid #ccc; }"
            + (modern ? ".period-table { border-left: 4px solid " + brandColor + "; }" : "");
    }

    private String buildHeader(ReportDataDTO data, String brandColor, boolean modern) {
        CompanyInfo c = data.getCompany();
        StringBuilder sb = new StringBuilder();
        sb.append("<table class='header'><tr>");

        sb.append("<td style='width:60%'>");
        if (c != null && c.getLogoDataUri() != null) {
            sb.append("<img src='").append(c.getLogoDataUri())
                    .append("' alt='Logo' style='max-width:110px; max-height:60px;'/>");
        }
        sb.append("<div class='company-name'>").append(esc(c != null ? c.getName() : "")).append("</div>");
        if (c != null && c.getIfu() != null && !c.getIfu().isBlank()) {
            sb.append("<div class='company-info'>IFU : ").append(esc(c.getIfu())).append("</div>");
        }
        if (c != null && c.getAdresse() != null && !c.getAdresse().isBlank()) {
            sb.append("<div class='company-info'>").append(esc(c.getAdresse())).append("</div>");
        }
        sb.append("</td>");

        sb.append("<td style='width:40%'>");
        sb.append("<div class='dgi'>BURKINA FASO</div>");
        sb.append("<div class='dgi'>Direction Générale des Impôts</div>");
        sb.append("<div class='report-title'").append(modern
                ? " style='border-bottom:2px solid " + brandColor + "; padding-bottom:4px;'" : "")
                .append(">").append(esc(safe(data.getReportLabel()))).append("</div>");
        sb.append("</td>");

        sb.append("</tr></table>");
        return sb.toString();
    }

    private String buildPeriodBlock(ReportDataDTO data) {
        StringBuilder sb = new StringBuilder();
        sb.append("<table class='period-table'><tr>");
        sb.append(periodCell("Période du", data.getPeriodStart()));
        sb.append(periodCell("au",         data.getPeriodEnd()));
        sb.append(periodCell("Généré le",  data.getGeneratedAt()));
        sb.append("</tr></table>");
        return sb.toString();
    }

    private String periodCell(String label, String value) {
        return "<td><div class='period-label'>" + esc(label) + "</div>"
                + "<div class='period-value'>" + esc(safe(value)) + "</div></td>";
    }

    private String buildXZContent(XZContent xz) {
        StringBuilder sb = new StringBuilder();

        sb.append("<div class='section-title'>Synthèse générale</div>");
        sb.append("<table class='totals'><tr>");
        sb.append("<th>Total TTC</th><th>Total HT</th><th>Total TVA</th><th>Remises</th><th>Autres enregistrements (avoirs)</th>");
        sb.append("</tr><tr>");
        sb.append("<td>").append(esc(safe(xz.getTotalAmount()))).append("</td>");
        sb.append("<td>").append(esc(safe(xz.getTotalTaxable()))).append("</td>");
        sb.append("<td>").append(esc(safe(xz.getTotalTax()))).append("</td>");
        sb.append("<td>").append(esc(safe(xz.getTotalDiscounts()))).append("</td>");
        sb.append("<td>").append(esc(safe(xz.getOtherAdjustments()))).append("</td>");
        sb.append("</tr></table>");

        if (isNotEmpty(xz.getByInvoiceType())) {
            sb.append("<div class='section-title'>Détail par type de facture</div>");
            sb.append("<table class='data'><tr>");
            sb.append("<th>Type</th><th>Nb</th><th>Total TTC</th><th>HT</th><th>TVA</th>");
            sb.append("</tr>");
            for (InvoiceTypeRow r : xz.getByInvoiceType()) {
                sb.append("<tr>");
                sb.append("<td>").append(esc(safe(r.getCode()))).append("</td>");
                sb.append("<td>").append(r.getCount() == null ? 0 : r.getCount()).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTotalAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxableAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxAmount()))).append("</td>");
                sb.append("</tr>");
            }
            sb.append("</table>");
        }

        if (isNotEmpty(xz.getByTaxGroup())) {
            sb.append("<div class='section-title'>Détail par groupe de taxe</div>");
            sb.append("<table class='data'><tr>");
            sb.append("<th>Groupe</th><th>Total TTC</th><th>HT</th><th>TVA</th>");
            sb.append("</tr>");
            for (TaxGroupRow r : xz.getByTaxGroup()) {
                sb.append("<tr>");
                sb.append("<td>").append(esc(safe(r.getLabel()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTotalAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxableAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxAmount()))).append("</td>");
                sb.append("</tr>");
            }
            sb.append("</table>");
        }

        if (isNotEmpty(xz.getByTypeAndTaxGroup())) {
            sb.append("<div class='section-title'>Groupes de taxe par type de facture</div>");
            sb.append("<table class='data'><tr>");
            sb.append("<th>Type</th><th>Groupe</th><th>Total TTC</th><th>HT</th><th>TVA</th>");
            sb.append("</tr>");
            for (TypeGroupRow r : xz.getByTypeAndTaxGroup()) {
                sb.append("<tr>");
                sb.append("<td>").append(esc(safe(r.getType()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getGroup()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTotalAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxableAmount()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getTaxAmount()))).append("</td>");
                sb.append("</tr>");
            }
            sb.append("</table>");
        }

        if (isNotEmpty(xz.getByPaymentMode())) {
            sb.append("<div class='section-title'>Détail par mode de paiement</div>");
            sb.append("<table class='data'><tr>");
            sb.append("<th>Mode de paiement</th><th>Montant</th>");
            sb.append("</tr>");
            for (PaymentModeRow r : xz.getByPaymentMode()) {
                sb.append("<tr>");
                sb.append("<td>").append(esc(safe(r.getMode()))).append("</td>");
                sb.append("<td>").append(esc(safe(r.getAmount()))).append("</td>");
                sb.append("</tr>");
            }
            sb.append("</table>");
        }

        if (xz.getIncompleteSalesCount() != null && xz.getIncompleteSalesCount() > 0) {
            sb.append("<div class='warn'>⚠ Ventes non certifiées : ")
              .append(xz.getIncompleteSalesCount())
              .append("</div>");
        }

        return sb.toString();
    }

    private String buildAContent(AContent a) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='section-title'>Détail des articles</div>");
        sb.append("<table class='data'><tr>");
        sb.append("<th>Code</th><th>Désignation</th><th>Catégorie</th><th>PU HT</th><th>TVA</th>")
          .append("<th>Qté vendue</th><th>Qté retour</th><th>Stock</th><th>Montant collecté</th>");
        sb.append("</tr>");

        if (a.getLines() != null) {
            for (ALine l : a.getLines()) {
                sb.append("<tr>");
                sb.append("<td>").append(esc(safe(l.getItemCode()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getItemDesignation()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getItemType()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getUnitPriceHT()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getTaxRate()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getQuantitySold()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getQuantityReturned()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getStockQuantity()))).append("</td>");
                sb.append("<td>").append(esc(safe(l.getCollectedAmount()))).append("</td>");
                sb.append("</tr>");
            }
        }
        sb.append("</table>");
        return sb.toString();
    }

    private boolean isNotEmpty(List<?> list) {
        return list != null && !list.isEmpty();
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    private boolean validColor(String color) {
        return color != null && color.matches("^#[0-9A-Fa-f]{6}$");
    }

    private String contrastColor(String color) {
        int red = Integer.parseInt(color.substring(1, 3), 16);
        int green = Integer.parseInt(color.substring(3, 5), 16);
        int blue = Integer.parseInt(color.substring(5, 7), 16);
        return (red * 299 + green * 587 + blue * 114) / 1000 >= 160 ? "#282828" : "#fff";
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
