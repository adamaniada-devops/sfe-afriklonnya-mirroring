package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.LicenseDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.persistence.EntityNotFoundException;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.FileCopyUtils;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.util.*;

@Service
@Slf4j
public class LicenseV1Service {

    private static final String LICENSE_NOT_FOUND = "Licence introuvable avec l'ID : ";
    private static final String TAXPAYER_NOT_FOUND_BY_IFU = "Contribuable introuvable avec l'IFU : ";
    private static final String PRODUCT_ID = "SFE-AFRIKLONNYA";
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final LocalDate EPOCH = LocalDate.of(2020, 1, 1);
    private static final int GROUP_SIZE = 6;

    private final LicenseRepository licenseRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final PublicKey publicKey;
    private final PrivateKey privateKey;

    public LicenseV1Service(
            LicenseRepository licenseRepository,
            TaxpayerRepository taxpayerRepository,
            ModelMapper modelMapper,
            @Value("${license.private-key}") Resource privateKeyResource,
            @Value("${license.public-key}") Resource publicKeyResource,
            @Value("${license.load-private-key:false}") boolean loadPrivateKey
    ) throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {

        this.licenseRepository = licenseRepository;
        this.taxpayerRepository = taxpayerRepository;
        this.modelMapper = modelMapper;

        if (!publicKeyResource.exists()) {
            throw new FileNotFoundException("Clé publique introuvable : " + publicKeyResource.getDescription());
        }
        this.publicKey = loadPublicKey(readKey(publicKeyResource));

        if (loadPrivateKey) {
            if (!privateKeyResource.exists()) {
                throw new FileNotFoundException("Clé privée introuvable : " + privateKeyResource.getDescription());
            }
            this.privateKey = loadPrivateKey(readKey(privateKeyResource));
            log.info("Clé privée chargée avec succès");
        } else {
            this.privateKey = null;
            log.info("Mode vérification uniquement – clé privée non chargée");
        }
    }

    // ==================================================================
    // CRUD LICENCES
    // ==================================================================

    @Transactional
    public LicenseResponseDTO createLicense(LicenseCreateDTO createDTO) {
        if (privateKey == null) {
            throw new IllegalStateException("La clé privée n'est pas chargée. Impossible de générer une licence.");
        }

        Taxpayer taxpayer = taxpayerRepository.findByIfu(createDTO.getTaxpayerIfu())
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_BY_IFU + createDTO.getTaxpayerIfu()));

        byte[] ifuBytes = taxpayer.getIfu().getBytes(StandardCharsets.UTF_8);
        if (ifuBytes.length > 255) {
            throw new IllegalArgumentException("L'IFU est trop long (max 255 octets)");
        }

        int daysSinceEpoch = (int) (createDTO.getExpiryDate().toEpochDay() - EPOCH.toEpochDay());
        if (daysSinceEpoch < 0 || daysSinceEpoch > 0xFFFF) {
            throw new IllegalArgumentException("Date d'expiration hors plage (2020-01-01 à 2199-12-31)");
        }
        int maxUsers = createDTO.getMaxUsers();
        if (maxUsers < 1 || maxUsers > 255) {
            throw new IllegalArgumentException("maxUsers doit être entre 1 et 255");
        }

        // Payload : [ifuLength(1)] [ifuBytes] [days(2)] [maxUsers(1)]
        ByteBuffer payloadBuffer = ByteBuffer.allocate(1 + ifuBytes.length + 2 + 1);
        payloadBuffer.put((byte) ifuBytes.length);
        payloadBuffer.put(ifuBytes);
        payloadBuffer.putShort((short) daysSinceEpoch);
        payloadBuffer.put((byte) maxUsers);
        byte[] payloadBytes = payloadBuffer.array();

        try {
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initSign(privateKey);
            sig.update(payloadBytes);
            byte[] signatureBytes = sig.sign();

            // Token : [payloadLength(1)] + payload + signature
            byte[] tokenBytes = new byte[1 + payloadBytes.length + signatureBytes.length];
            tokenBytes[0] = (byte) payloadBytes.length;
            System.arraycopy(payloadBytes, 0, tokenBytes, 1, payloadBytes.length);
            System.arraycopy(signatureBytes, 0, tokenBytes, 1 + payloadBytes.length, signatureBytes.length);

            String tokenBase32 = encodeBase32(tokenBytes);
            String formattedKey = formatKey(tokenBase32);

            LicenseEntity entity = LicenseEntity.builder()
                    .licenseKey(formattedKey)
                    .signature(encodeBase32(signatureBytes))
                    .expiryDate(createDTO.getExpiryDate())
                    .maxUsers(maxUsers)
                    .revoked(false)
                    .taxpayerIfu(taxpayer.getIfu())
                    .taxpayerName(taxpayer.getTradeName())
                    .build();

            entity = licenseRepository.save(entity);
            return mapToResponse(entity);
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur lors de la génération de la signature", e);
        }
    }

    @Transactional
    public LicenseResponseDTO activateLicense(LicenseActivationDTO activationDTO) {
        String formattedKey = activationDTO.getLicenseKey();
        String rawBase32 = formattedKey.replace("-", "");
        if (rawBase32.isEmpty()) {
            throw new IllegalArgumentException("Clé vide");
        }

        byte[] tokenBytes = decodeBase32(rawBase32);
        if (tokenBytes.length < 2) {
            throw new IllegalArgumentException("Token invalide");
        }

        int payloadLength = tokenBytes[0] & 0xFF;
        if (payloadLength > tokenBytes.length - 1) {
            throw new IllegalArgumentException("Token invalide");
        }

        byte[] payloadBytes = Arrays.copyOfRange(tokenBytes, 1, 1 + payloadLength);
        byte[] signatureBytes = Arrays.copyOfRange(tokenBytes, 1 + payloadLength, tokenBytes.length);

        try {
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initVerify(publicKey);
            sig.update(payloadBytes);
            if (!sig.verify(signatureBytes)) {
                throw new SecurityException("Signature invalide – licence corrompue");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur interne lors de la vérification de signature", e);
        }

        ByteBuffer buffer = ByteBuffer.wrap(payloadBytes);
        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("Payload invalide");
        }
        int ifuLength = buffer.get() & 0xFF;
        if (ifuLength > buffer.remaining()) {
            throw new IllegalArgumentException("Payload invalide");
        }
        byte[] ifuBytes = new byte[ifuLength];
        buffer.get(ifuBytes);
        String ifu = new String(ifuBytes, StandardCharsets.UTF_8);
        if (buffer.remaining() < 3) {
            throw new IllegalArgumentException("Payload invalide");
        }
        short daysShort = buffer.getShort();
        int days = daysShort & 0xFFFF;
        LocalDate expiryDate = EPOCH.plusDays(days);
        int maxUsers = buffer.get() & 0xFF;

        if (expiryDate.isBefore(LocalDate.now())) {
            throw new IllegalStateException("La licence a expiré");
        }
        if (licenseRepository.existsByLicenseKey(formattedKey)) {
            throw new IllegalStateException("Cette licence est déjà activée");
        }

        Taxpayer taxpayer = taxpayerRepository.findByIfu(ifu)
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_BY_IFU + ifu));

        LicenseEntity entity = LicenseEntity.builder()
                .licenseKey(formattedKey)
                .signature(encodeBase32(signatureBytes))
                .expiryDate(expiryDate)
                .maxUsers(maxUsers)
                .revoked(false)
                .taxpayerIfu(ifu)
                .taxpayerName(taxpayer.getTradeName())
                .build();

        entity = licenseRepository.save(entity);
        return mapToResponse(entity);
    }

    @Transactional(readOnly = true)
    public Page<LicenseResponseDTO> getAllLicenses(Specification<LicenseEntity> spec, Pageable pageable) {
        return licenseRepository.findAll(spec, pageable)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public LicenseResponseDTO getLicenseById(UUID id) {
        LicenseEntity entity = licenseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_NOT_FOUND + id));
        return mapToResponse(entity);
    }

    @Transactional
    public LicenseResponseDTO updateLicense(LicenseUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO);
        UUID id = updateDTO.getId();
        Integer version = updateDTO.getVersion();

        LicenseEntity existing = licenseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_NOT_FOUND + id));

        if (!existing.getVersion().equals(version)) {
            throw new IllegalStateException("Conflit de version pour la licence " + id);
        }

        existing.setRevoked(updateDTO.getRevoked());
        existing = licenseRepository.save(existing);
        return mapToResponse(existing);
    }

    @Transactional
    public void revokeLicense(UUID id) {
        LicenseEntity entity = licenseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_NOT_FOUND + id));
        entity.setRevoked(true);
        licenseRepository.save(entity);
    }

    @Transactional
    public void deleteLicense(UUID id) {
        LicenseEntity entity = licenseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_NOT_FOUND + id));
        entity.setDeleted(true);
        licenseRepository.save(entity);
    }

    @Transactional
    public void deleteLicensesInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            List<LicenseEntity> licenses = licenseRepository.findAllById(ids);
            licenses.forEach(l -> l.setDeleted(true));
            licenseRepository.saveAll(licenses);
        }
    }

    // ==================================================================
    // VÉRIFICATION
    // ==================================================================

    public LicensePayload verifyLicense(String licenseKey) {
        String rawBase32 = licenseKey.replace("-", "");
        byte[] tokenBytes = decodeBase32(rawBase32);
        if (tokenBytes.length < 2) {
            throw new IllegalArgumentException("Token invalide");
        }
        int payloadLength = tokenBytes[0] & 0xFF;
        if (payloadLength > tokenBytes.length - 1) {
            throw new IllegalArgumentException("Token invalide");
        }
        byte[] payloadBytes = Arrays.copyOfRange(tokenBytes, 1, 1 + payloadLength);
        byte[] signatureBytes = Arrays.copyOfRange(tokenBytes, 1 + payloadLength, tokenBytes.length);

        try {
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initVerify(publicKey);
            sig.update(payloadBytes);
            if (!sig.verify(signatureBytes)) {
                throw new SecurityException("Signature invalide – licence corrompue");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur interne lors de la vérification de signature", e);
        }

        ByteBuffer buffer = ByteBuffer.wrap(payloadBytes);
        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("Payload invalide");
        }
        int ifuLength = buffer.get() & 0xFF;
        if (ifuLength > buffer.remaining()) {
            throw new IllegalArgumentException("Payload invalide");
        }
        byte[] ifuBytes = new byte[ifuLength];
        buffer.get(ifuBytes);
        String ifu = new String(ifuBytes, StandardCharsets.UTF_8);
        if (buffer.remaining() < 3) {
            throw new IllegalArgumentException("Payload invalide");
        }
        int days = buffer.getShort() & 0xFFFF;
        LocalDate expiryDate = EPOCH.plusDays(days);
        int maxUsers = buffer.get() & 0xFF;

        return new LicensePayload(
                null,
                ifu,
                null,
                PRODUCT_ID,
                expiryDate,
                maxUsers
        );
    }

    // Surcharge conservée pour compatibilité
    public LicensePayload verifyLicense(String licenseKey, PublicKey publicKey) {
        return verifyLicense(licenseKey);
    }

    // ==================================================================
    // CHARGEMENT DES CLÉS
    // ==================================================================

    private String readKey(Resource resource) throws IOException {
        try (Reader reader = new InputStreamReader(resource.getInputStream())) {
            return FileCopyUtils.copyToString(reader);
        }
    }

    private PrivateKey loadPrivateKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String content = keyPEM
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(content);
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        return keyFactory.generatePrivate(keySpec);
    }

    private PublicKey loadPublicKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String content = keyPEM
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(content);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        return keyFactory.generatePublic(keySpec);
    }

    // ==================================================================
    // MAPPING
    // ==================================================================

    private LicenseResponseDTO mapToResponse(LicenseEntity entity) {
        LicenseResponseDTO dto = modelMapper.map(entity, LicenseResponseDTO.class);
        dto.setLicenseKey(entity.getLicenseKey());
        return dto;
    }

    // ==================================================================
    // CLASSE PAYLOAD
    // ==================================================================

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LicensePayload {
        private String k;
        private String ifu;
        private String name;
        private String p;
        private LocalDate exp;
        private int max;
    }

    // ==================================================================
    // UTILITAIRES BASE32 ET FORMATAGE
    // ==================================================================

    private String encodeBase32(byte[] data) {
        int buffer = 0;
        int bitsLeft = 0;
        StringBuilder sb = new StringBuilder();
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                sb.append(BASE32_ALPHABET.charAt(index));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            sb.append(BASE32_ALPHABET.charAt(index));
        }
        return sb.toString();
    }

    private byte[] decodeBase32(String input) {
        String normalized = input.toUpperCase(Locale.ROOT).replace("=", "");
        int buffer = 0;
        int bitsLeft = 0;
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        for (char c : normalized.toCharArray()) {
            int value = BASE32_ALPHABET.indexOf(c);
            if (value < 0) {
                throw new IllegalArgumentException("Caractère invalide en Base32 : " + c);
            }
            buffer = (buffer << 5) | value;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                baos.write((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return baos.toByteArray();
    }

    private String formatKey(String rawBase32) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rawBase32.length(); i++) {
            if (i > 0 && i % GROUP_SIZE == 0) {
                sb.append('-');
            }
            sb.append(rawBase32.charAt(i));
        }
        return sb.toString();
    }
}
