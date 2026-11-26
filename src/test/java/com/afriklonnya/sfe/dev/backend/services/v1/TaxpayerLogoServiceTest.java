package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.TaxpayerLogo;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerLogoRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaxpayerLogoServiceTest {

    @Mock
    private TaxpayerLogoRepository logoRepository;

    @Mock
    private TaxpayerRepository taxpayerRepository;

    @InjectMocks
    private TaxpayerLogoService service;

    @Test
    void uploadNormalizesValidPngAndMarksTaxpayer() throws Exception {
        UUID taxpayerId = UUID.randomUUID();
        Taxpayer taxpayer = new Taxpayer();
        taxpayer.setId(taxpayerId);
        when(taxpayerRepository.findById(taxpayerId)).thenReturn(Optional.of(taxpayer));
        when(logoRepository.findById(taxpayerId)).thenReturn(Optional.empty());

        service.upload(taxpayerId, imageUpload("logo.png", 32, 24));

        ArgumentCaptor<TaxpayerLogo> logoCaptor = ArgumentCaptor.forClass(TaxpayerLogo.class);
        verify(logoRepository).save(logoCaptor.capture());
        TaxpayerLogo savedLogo = logoCaptor.getValue();
        assertEquals(taxpayer, savedLogo.getTaxpayer());
        assertNotNull(ImageIO.read(new java.io.ByteArrayInputStream(savedLogo.getImageData())));
        assertTrue(taxpayer.isHasPdfLogo());
        verify(taxpayerRepository).save(taxpayer);
    }

    @Test
    void rejectsNonImageFilesBeforeAccessingTaxpayerData() {
        MockMultipartFile file = new MockMultipartFile("file", "logo.svg", "image/svg+xml", "<svg/>".getBytes());

        assertThrows(IllegalArgumentException.class, () -> service.upload(UUID.randomUUID(), file));
        verifyNoInteractions(logoRepository, taxpayerRepository);
    }

    @Test
    void rejectsOversizedAndOverdimensionImages() throws Exception {
        byte[] oversized = new byte[(int) TaxpayerLogoService.MAX_UPLOAD_BYTES + 1];
        MockMultipartFile oversizedFile = new MockMultipartFile("file", "logo.png", "image/png", oversized);
        assertThrows(IllegalArgumentException.class, () -> service.upload(UUID.randomUUID(), oversizedFile));

        MockMultipartFile wideImage = imageUpload("wide.png", 2049, 1);
        assertThrows(IllegalArgumentException.class, () -> service.upload(UUID.randomUUID(), wideImage));
        verifyNoInteractions(logoRepository, taxpayerRepository);
    }

    private MockMultipartFile imageUpload(String name, int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return new MockMultipartFile("file", name, "image/png", output.toByteArray());
    }
}
