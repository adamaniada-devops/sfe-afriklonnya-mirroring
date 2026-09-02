package com.afriklonnya.sfe.dev.backend.controllers.v1;

import com.afriklonnya.sfe.dev.backend.dtos.pdf.InvoiceDataDTO;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoiceDataService;
import com.afriklonnya.sfe.dev.backend.services.v1.pdf.InvoicePdfService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InvoicePdfV1Controller {

    private final InvoiceDataService invoiceDataService;
    private final InvoicePdfService invoicePdfService;

    @GetMapping(value = "/v1/public/facture-certifiee", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> generateJolieInvoice() throws Exception {
        InvoiceDataDTO invoiceData = invoiceDataService.getInvoiceData("4/2024");
        byte[] pdfBytes = invoicePdfService.generatePdf(invoiceData);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.inline().filename("facture_certifiee.pdf").build());
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
