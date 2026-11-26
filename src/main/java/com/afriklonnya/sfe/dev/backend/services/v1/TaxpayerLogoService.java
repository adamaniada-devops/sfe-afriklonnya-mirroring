package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.TaxpayerLogo;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerLogoRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaxpayerLogoService {

    public static final long MAX_UPLOAD_BYTES = 2L * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 4_000_000L;
    private static final int MAX_IMAGE_DIMENSION = 2048;

    private final TaxpayerLogoRepository logoRepository;
    private final TaxpayerRepository taxpayerRepository;

    @Transactional
    public void upload(UUID taxpayerId, MultipartFile upload) throws IOException {
        if (upload == null || upload.isEmpty()) {
            throw new IllegalArgumentException("Sélectionnez un fichier logo.");
        }
        if (upload.getSize() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("Le logo ne doit pas dépasser 2 Mo.");
        }

        byte[] normalizedImage = normalizeImage(upload.getBytes());
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable : " + taxpayerId));

        TaxpayerLogo logo = logoRepository.findById(taxpayerId).orElseGet(TaxpayerLogo::new);
        logo.setTaxpayer(taxpayer);
        logo.setImageData(normalizedImage);
        logoRepository.save(logo);

        taxpayer.setHasPdfLogo(true);
        taxpayerRepository.save(taxpayer);
    }

    @Transactional(readOnly = true)
    public byte[] getImage(UUID taxpayerId) {
        return logoRepository.findById(taxpayerId)
                .map(TaxpayerLogo::getImageData)
                .orElseThrow(() -> new EntityNotFoundException("Logo introuvable pour le contribuable : " + taxpayerId));
    }

    @Transactional(readOnly = true)
    public String getDataUri(UUID taxpayerId) {
        return logoRepository.findById(taxpayerId)
                .map(logo -> "data:image/png;base64," + Base64.getEncoder().encodeToString(logo.getImageData()))
                .orElse(null);
    }

    @Transactional
    public void delete(UUID taxpayerId) {
        Taxpayer taxpayer = taxpayerRepository.findById(taxpayerId)
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable : " + taxpayerId));
        if (!logoRepository.existsById(taxpayerId)) {
            throw new EntityNotFoundException("Aucun logo à supprimer pour le contribuable : " + taxpayerId);
        }
        logoRepository.deleteById(taxpayerId);
        taxpayer.setHasPdfLogo(false);
        taxpayerRepository.save(taxpayer);
    }

    private byte[] normalizeImage(byte[] uploadedBytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(uploadedBytes))) {
            if (input == null) {
                throw new IllegalArgumentException("Le fichier sélectionné n'est pas une image PNG ou JPEG valide.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Seuls les logos PNG et JPEG sont acceptés.");
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName();
                if (!"png".equalsIgnoreCase(format) && !"jpeg".equalsIgnoreCase(format) && !"jpg".equalsIgnoreCase(format)) {
                    throw new IllegalArgumentException("Seuls les logos PNG et JPEG sont acceptés.");
                }

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new IllegalArgumentException("Le logo ne doit pas dépasser 2048 × 2048 pixels.");
                }

                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new IllegalArgumentException("Impossible de décoder le logo fourni.");
                }
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "png", output)) {
                    throw new IllegalStateException("Le logo n'a pas pu être converti au format PNG.");
                }
                byte[] normalized = output.toByteArray();
                if (normalized.length > MAX_UPLOAD_BYTES) {
                    throw new IllegalArgumentException("Le logo converti dépasse la taille maximale de 2 Mo.");
                }
                return normalized;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("Le fichier logo est illisible ou endommagé.", exception);
        }
    }
}
