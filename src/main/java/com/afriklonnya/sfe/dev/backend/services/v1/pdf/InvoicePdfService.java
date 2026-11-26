package com.afriklonnya.sfe.dev.backend.services.v1.pdf;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO.*;
import com.afriklonnya.sfe.dev.backend.enums.PdfTemplate;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class InvoicePdfService {

    public byte[] generatePdf(InvoiceDataDTO data) throws Exception {
        String qrCodeBase64 = generateQRCodeBase64(data.getSecurity().getQrCodeUrl());
        String htmlContent = buildHtml(data, qrCodeBase64);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        builder.withHtmlContent(htmlContent, "/");
        builder.toStream(out);
        builder.run();
        return out.toByteArray();
    }

    /** Synthèse par groupe de taxation (spec §3.o à §3.q). */
    private String buildGroupTable(List<InvoiceDataDTO.GroupLine> groups) {
        StringBuilder sb = new StringBuilder();
        sb.append("        <table style=\"width:100%; border-collapse: collapse; margin-top: 8px; font-size: 10px;\">\n")
          .append("            <thead><tr>")
          .append("<th style=\"border:1px solid #999;\">Groupe</th>")
          .append("<th style=\"border:1px solid #999;\">Taux</th>")
          .append("<th style=\"border:1px solid #999;\">Total ventes HT</th>")
          .append("<th style=\"border:1px solid #999;\">Montant taxable</th>")
          .append("<th style=\"border:1px solid #999;\">Impôt</th>")
          .append("</tr></thead>\n<tbody>\n");
        for (InvoiceDataDTO.GroupLine g : groups) {
            sb.append("<tr>")
              .append("<td style=\"border:1px solid #999; text-align:center;\">").append(g.getGroup()).append("</td>")
              .append("<td style=\"border:1px solid #999; text-align:center;\">").append(g.getRate()).append("</td>")
              .append("<td style=\"border:1px solid #999; text-align:right;\">").append(g.getSalesHT()).append("</td>")
              .append("<td style=\"border:1px solid #999; text-align:right;\">").append(g.getTaxable()).append("</td>")
              .append("<td style=\"border:1px solid #999; text-align:right;\">").append(g.getTax()).append("</td>")
              .append("</tr>\n");
        }
        sb.append("</tbody></table>\n");
        return sb.toString();
    }

    private String generateQRCodeBase64(String data) throws Exception {
        QRCodeWriter qrCodeWriter = new QRCodeWriter();
        // Spec SECeF annexe §5 : niveau de correction d'erreur M (15 %)
        Map<EncodeHintType, Object> hints = Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        BitMatrix bitMatrix = qrCodeWriter.encode(data, BarcodeFormat.QR_CODE, 200, 200, hints);
        ByteArrayOutputStream qrOut = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", qrOut);
        return Base64.getEncoder().encodeToString(qrOut.toByteArray());
    }

    private String buildHtml(InvoiceDataDTO data, String qrCodeBase64) {
        CompanyInfo company = data.getCompany();
        ClientInfo client = data.getClient();
        SecurityInfo sec = data.getSecurity();
        boolean compact = data.getTemplate() == PdfTemplate.COMPACT;
        boolean modern = data.getTemplate() == PdfTemplate.MODERN;
        String brandColor = validColor(company.getBrandColor()) ? company.getBrandColor() : "#5B9BD5";
        String brandTextColor = contrastColor(brandColor);
        String pageMargin = compact ? "0.6cm" : "1cm";
        String bodyFontSize = compact ? "9px" : "11px";
        String boxBorderWidth = compact ? "2px" : "3px";
        String boxPadding = compact ? "12px" : "20px";
        String boxMargin = compact ? "10px" : "20px";
        String titleFontSize = compact ? "14px" : "16px";
        String tableCellPadding = compact ? "4px" : "6px";
        String totalFontSize = compact ? "15px" : "18px";
        String totalMarginTop = compact ? "14px" : "25px";
        String securityPadding = compact ? "7px" : "10px";
        String securityMarginTop = compact ? "16px" : "30px";
        String qrSize = compact ? "90px" : "110px";
        String boxBorder = modern ? "0; border-top: 5px solid " + brandColor
                : boxBorderWidth + " solid " + brandColor;
        String boxRadius = modern ? "0" : "20px";
        String titleStyle = modern ? "background: " + brandColor + "; color: " + brandTextColor + "; padding: 7px;"
                : "color: " + brandColor + ";";
        String itemHeaderColor = modern ? brandColor : "#D9D9D9";
        String clientHeaderColor = modern ? brandColor : "#808080";
        String footerHtml = company.getPdfFooter() == null || company.getPdfFooter().isBlank() ? ""
                : "<div class=\"custom-footer\">" + escapeHtml(company.getPdfFooter()) + "</div>";

        // Construction des lignes d'articles
        StringBuilder itemsHtml = new StringBuilder();
        for (InvoiceItem item : data.getItems()) {
            itemsHtml.append("<tr>")
                    .append("<td style=\"text-align: center;\">").append(item.getNumero()).append("</td>")
                    .append("<td>").append(item.getDesignation()).append("</td>")
                    .append("<td style=\"text-align: right;\">").append(item.getPrixUnitaire()).append("</td>")
                    .append("<td style=\"text-align: center;\">").append(item.getQuantiteLabel() != null ? item.getQuantiteLabel() : String.valueOf(item.getQuantite())).append("</td>")
                    .append("<td style=\"text-align: right;\">").append(item.getMontant()).append("</td>")
                    .append("</tr>");
        }

        // ---- MENTIONS LÉGALES DYNAMIQUES ----
        StringBuilder headerLines = new StringBuilder();

        // DUPLICATA (en rouge, gras)
        if (data.isDuplicate()) {
            headerLines.append("<div style=\"color: red; font-weight: bold; font-size: 18px; text-align: center; margin: 10px 0;\">DUPLICATA</div>");
        }

        // FACTURE D'AVOIR (avec nature)
        if (data.isAvoir()) {
            String avoirLabel = data.getAvoirNatureLabel() != null && !data.getAvoirNatureLabel().isEmpty()
                    ? " (" + data.getAvoirNatureLabel() + ")"
                    : "";
            headerLines.append("<div style=\"color: #C00000; font-weight: bold; font-size: 16px; text-align: center; margin: 5px 0;\">FACTURE D'AVOIR").append(avoirLabel).append("</div>");
        }

        // EXPORTATION
        if (data.isExportation()) {
            headerLines.append("<div style=\"color: #1E4E79; font-weight: bold; font-size: 14px; text-align: center; margin: 5px 0;\">EXPORTATION</div>");
        }

        // ACOMPTE
        if (data.isAcompte()) {
            headerLines.append("<div style=\"color: #7030A0; font-weight: bold; font-size: 14px; text-align: center; margin: 5px 0;\">D'ACOMPTE</div>");
        }

        // Timbre quittance (si règlement en espèces)
        String timbreHtml = "";
        if (data.getTimbreQuittance() != null && data.getTimbreQuittance().compareTo(BigDecimal.ZERO) > 0) {
            String timbreFormatted = NumberFormat.getNumberInstance(Locale.FRENCH)
                    .format(data.getTimbreQuittance()) + " FCFA";
            timbreHtml = "<div style=\"text-align: right; font-size: 11px; margin-top: 5px; font-weight: bold;\">" +
                    "Montant timbre quittance en cas de règlement en espèce : " + timbreFormatted +
                    "</div>";
        }

        // Détermination du titre de la facture
        String invoiceTitle = "FACTURE DE VENTE";
        if (data.isAvoir()) invoiceTitle = "FACTURE D'AVOIR";
        else if (data.isAcompte()) invoiceTitle = "FACTURE D'ACOMPTE";
        else if (data.isExportation() && !data.isAcompte()) invoiceTitle = "FACTURE D'EXPORTATION";

        // ---- TEMPLATE HTML COMPLET ----
        return "<!DOCTYPE html>\n" +
                "<html lang=\"fr\">\n" +
                "<head>\n" +
                "    <meta charset=\"UTF-8\"/>\n" +
                "    <title>Facture électronique certifiée N°" + data.getInvoiceNumber() + "</title>\n" +
                "    <style>\n" +
                "        @page { size: A4; margin: " + pageMargin + "; }\n" +
                "        body { font-family: 'Helvetica', 'Arial', sans-serif; color: #333; line-height: 1.3; font-size: " + bodyFontSize + "; }\n" +
                "        .invoice-box { border: " + boxBorder + "; border-radius: " + boxRadius + "; padding: " + boxPadding + "; margin-bottom: " + boxMargin + "; }\n" +
                "        .header-table, .item-table { width: 100%; border-collapse: collapse; }\n" +
                "        .client-section { width: 40%; border: 1px solid #CCC; vertical-align: top; }\n" +
                "        .client-header { background-color: " + clientHeaderColor + "; color: white; padding: 5px; font-weight: bold; text-align: center; }\n" +
                "        .invoice-title { text-align: center; font-weight: bold; font-size: " + titleFontSize + "; margin-top: 12px; margin-bottom: 5px; " + titleStyle + " }\n" +
                "        .item-table th { background-color: " + itemHeaderColor + "; color: " + (modern ? brandTextColor : "#333") + "; border: 1px solid #999; padding: " + tableCellPadding + "; text-align: center; }\n" +
                "        .item-table td { border: 1px solid #CCC; padding: " + tableCellPadding + "; vertical-align: middle; }\n" +
                "        .total-section { text-align: right; font-size: " + totalFontSize + "; font-weight: bold; margin-top: " + totalMarginTop + "; text-decoration: underline; }\n" +
                "        .security-box { border: 2px solid #70AD47; border-radius: 12px; padding: " + securityPadding + "; margin-top: " + securityMarginTop + "; }\n" +
                "        .security-title { text-align: center; font-size: 10px; font-weight: bold; margin-bottom: 8px; }\n" +
                "        .qr-code { width: " + qrSize + "; height: " + qrSize + "; }\n" +
                "        .client-label { white-space: nowrap; font-weight: bold; }\n" +
                "        tr, .security-box, .custom-footer { page-break-inside: avoid; }\n" +
                "        thead { display: table-header-group; }\n" +
                "        .custom-footer { margin-top: 8px; padding-top: 5px; border-top: 1px solid #ccc; text-align: center; font-size: 9px; }\n" +
                "    </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "    <div class=\"invoice-box\">\n" +
                "        <table class=\"header-table\">\n" +
                "            <tr>\n" +
                "                <td style=\"width: 60%; vertical-align: top;\">\n" +
                "                    " + (company.getLogoDataUri() != null
                        ? "<img src=\"" + company.getLogoDataUri() + "\" alt=\"Logo\" style=\"max-width: 110px; max-height: 60px;\"/><br/>"
                        : "") +
                "                    <b>" + company.getName() + "</b><br/>\n" +
                "                    Point de vente : " + company.getPointVente() + "<br/>\n" +
                "                    IFU : " + company.getIfu() + "<br/>\n" +
                "                    " + company.getAdresse() + "<br/>\n" +
                "                    " + (company.getCadastre() != null && !company.getCadastre().isBlank() ? "Adresse cadastrale : " + company.getCadastre() + "<br/>\n                    " : "") +
                (company.getContact() != null && !company.getContact().isBlank() ? "Contact : " + company.getContact() + "<br/>\n                    " : "") +
                "                    Opérateur : " + company.getOperateur() + "\n" +
                "                </td>\n" +
                "                <td class=\"client-section\">\n" +
                "                    <div class=\"client-header\">CLIENT</div>\n" +
                "                    <table style=\"width:100%; border-collapse: collapse;\">\n" +
                "                        <tr>\n" +
                "                            <td style=\"width:65%; vertical-align: top; padding: 5px;\">\n" +
                "                                <div><strong>Type :</strong> " + client.getType() + "</div>\n" +
                "                                <div><strong>Nom :</strong> " + client.getNom() + "</div>\n" +
                "                                <div><strong>IFU :</strong> " + client.getIfu() + "</div>\n" +
                "                                <div><strong>RCCM :</strong> " + client.getRccm() + "</div>\n" +
                "                                <div><strong>Adresse :</strong> " + client.getAdresse() + "</div>\n" +
                "                                <div><strong>Contact :</strong> " + client.getContact() + "</div>\n" +
                "                            </td>\n" +
                "                            <td style=\"width:35%; vertical-align: middle; text-align: center;\">\n" +
                "                                " + (client.getTypeClientLibelle() != null ? "<span class=\"client-label\">" + client.getTypeClientLibelle() + "</span>" : "") + "\n" +
                "                            </td>\n" +
                "                        </tr>\n" +
                "                    </table>\n" +
                "                </td>\n" +
                "            </tr>\n" +
                "        </table>\n" +
                "        <!-- MENTIONS LÉGALES -->\n" +
                headerLines.toString() +
                "        <div class=\"invoice-title\">" + invoiceTitle + "</div>\n" +
                "        <div style=\"text-align: center;\">Facture # " + data.getInvoiceNumber() + "</div>\n" +
                "        <table class=\"item-table\" style=\"margin-top: 15px;\">\n" +
                "            <thead>\n" +
                "                <tr>\n" +
                "                    <th style=\"width: 8%;\">#</th>\n" +
                "                    <th style=\"width: 45%; text-align: left;\">Désignation</th>\n" +
                "                    <th style=\"width: 20%;\">Prix unitaire</th>\n" +
                "                    <th style=\"width: 12%;\">Quantité</th>\n" +
                "                    <th style=\"width: 15%;\">Montant</th>\n" +
                "                </tr>\n" +
                "            </thead>\n" +
                "            <tbody>\n" +
                itemsHtml.toString() +
                "            </tbody>\n" +
                "        </table>\n" +
                (data.getGroupSummaries() != null && !data.getGroupSummaries().isEmpty()
                        ? buildGroupTable(data.getGroupSummaries()) : "") +
                "        <div class=\"total-section\">Total TTC : " + data.getTotalTTC() + "</div>\n" +
                (data.getTotalAmountInWords() != null && !data.getTotalAmountInWords().isBlank()
                        ? "        <div style=\"font-size: 10px; margin-top: 4px;\">Arrêté à : " + data.getTotalAmountInWords() + "</div>\n" : "") +
                (data.getPsvbLabel() != null
                        ? "        <div style=\"font-size: 10px; margin-top: 4px;\">" + data.getPsvbLabel() + "</div>\n" : "") +
                (data.getPaymentLines() != null && !data.getPaymentLines().isEmpty()
                        ? "        <div style=\"font-size: 10px; margin-top: 4px;\">Mode(s) de paiement : " + String.join(" ; ", data.getPaymentLines()) + "</div>\n" : "") +
                (data.getIssueDateTime() != null && !data.getIssueDateTime().isBlank()
                        ? "        <div style=\"font-size: 10px; margin-top: 4px;\">Date et heure d'établissement : " + data.getIssueDateTime() + "</div>\n" : "") +
                timbreHtml +
                "    </div>\n" +
                "    <div class=\"security-box\">\n" +
                "        <div class=\"security-title\">--- ÉLÉMENTS DE SÉCURITÉ DE LA FACTURE ÉLECTRONIQUE CERTIFIÉE ---</div>\n" +
                "        <table width=\"100%\" style=\"border-collapse: collapse;\">\n" +
                "            <tr>\n" +
                "                <td style=\"width: 25%; text-align: center;\">\n" +
                "                    <img src=\"data:image/png;base64," + qrCodeBase64 + "\" class=\"qr-code\" alt=\"QR Code\"/>\n" +
                "                </td>\n" +
                "                <td style=\"vertical-align: middle; font-size: 9px;\">\n" +
                "                    Code SECEF/DGI : <b style=\"font-size: 11px;\">" + sec.getCodeSecef() + "</b><br/>\n" +
                "                    SECEF NIM : " + sec.getNim() + "<br/>\n" +
                "                    SECEF Compteurs : " + sec.getCompteurs() + "<br/>\n" +
                "                    SECEF Heure : " + sec.getHeure() + "\n" +
                "                </td>\n" +
                "                <td style=\"vertical-align: bottom; font-weight: bold; font-size: 12px;\">ISF: " + sec.getIsf() + "</td>\n" +
                "            </tr>\n" +
                "        </table>\n" +
                "    </div>\n" +
                "    <div style=\"text-align: center; margin-top: 15px; font-size: 9px;\">\n" +
                "        Service d'impôts : " + data.getServiceImpots() + " - Régime d'imposition : " + data.getRegimeImposition() + "\n" +
                "    </div>\n" +
                "    <div style=\"text-align: center; margin-top: 5px; font-size: 9px;\">\n" +
                "        Compte(s) Bancaire(s) : " + data.getComptesBancaires() + "\n" +
                "    </div>\n" +
                footerHtml +
                "</body>\n" +
                "</html>";
    }

    private boolean validColor(String color) {
        return color != null && color.matches("^#[0-9A-Fa-f]{6}$");
    }

    private String contrastColor(String color) {
        int red = Integer.parseInt(color.substring(1, 3), 16);
        int green = Integer.parseInt(color.substring(3, 5), 16);
        int blue = Integer.parseInt(color.substring(5, 7), 16);
        return (red * 299 + green * 587 + blue * 114) / 1000 >= 160 ? "#222" : "#fff";
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
