package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.LicenseDTO.*;
import com.afriklonnya.sfe.dev.backend.entities.LicenseEntity;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import com.afriklonnya.sfe.dev.backend.repositories.TaxpayerRepository;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Slf4j
public class LicenseV1Service {

    private static final String LICENSE_NOT_FOUND = "Licence introuvable avec l'ID : ";
    private static final String TAXPAYER_NOT_FOUND_BY_IFU = "Contribuable introuvable avec l'IFU : ";
    private static final String PRODUCT_ID = "SFE-AFRIKLONNYA";
    private static final LocalDate EPOCH = LocalDate.of(2020, 1, 1);

    private static final byte PAYLOAD_VERSION_V2 = 0x02;
    private static final int MIN_IFU_LENGTH = 3;
    private static final long ACTIVATION_WINDOW_HOURS = 1;
    private static final int ED25519_SIGNATURE_LENGTH = 64;
    private static final String SIGNATURE_ALGORITHM = "Ed25519";

    /** Alphabet Base32 RFC 4648 — majuscules A-Z + 2-7. */
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private static final int[] BASE32_DECODE_TABLE = new int[256];
    static {
        Arrays.fill(BASE32_DECODE_TABLE, -1);
        for (int i = 0; i < BASE32_ALPHABET.length(); i++) {
            char c = BASE32_ALPHABET.charAt(i);
            BASE32_DECODE_TABLE[c] = i;
            BASE32_DECODE_TABLE[Character.toLowerCase(c)] = i;
        }
    }

    // ==================================================================
    // FORMATAGE VISUEL DE LA CLÉ
    // ==================================================================

    private static final int GROUP_SIZE = 6;
    private static final char GROUP_SEPARATOR = '-';

    private static final String SANITIZE_PATTERN = "[\"'\u201C\u201D\u2018\u2019\\s.\\-]";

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
            log.info("Clé privée Ed25519 chargée avec succès (encodage Base32)");
        } else {
            this.privateKey = null;
            log.info("Mode vérification uniquement – clé privée non chargée");
        }
    }

    // ==================================================================
    // CRUD LICENCES
    // ==================================================================

    @Transactional(readOnly = true)
    public LicenseResponseDTO createLicense(LicenseCreateDTO createDTO) {
        if (privateKey == null) {
            throw new IllegalStateException("La clé privée n'est pas chargée. Impossible de générer une licence.");
        }

        Taxpayer taxpayer = taxpayerRepository.findByIfu(createDTO.getTaxpayerIfu())
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_BY_IFU + createDTO.getTaxpayerIfu()));

        byte[] ifuBytes = taxpayer.getIfu().getBytes(StandardCharsets.UTF_8);
        if (ifuBytes.length < MIN_IFU_LENGTH) {
            throw new IllegalArgumentException("L'IFU est trop court (min " + MIN_IFU_LENGTH + " octets)");
        }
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

        Instant deadlineInstant = Instant.now().plus(ACTIVATION_WINDOW_HOURS, ChronoUnit.HOURS);
        long activationDeadlineSec = deadlineInstant.getEpochSecond();
        if (activationDeadlineSec < 0 || activationDeadlineSec > 0xFFFFFFFFL) {
            throw new IllegalStateException("Deadline d'activation hors plage uint32");
        }

        ByteBuffer payloadBuffer = ByteBuffer.allocate(1 + 1 + ifuBytes.length + 2 + 1 + 4);
        payloadBuffer.put(PAYLOAD_VERSION_V2);
        payloadBuffer.put((byte) ifuBytes.length);
        payloadBuffer.put(ifuBytes);
        payloadBuffer.putShort((short) daysSinceEpoch);
        payloadBuffer.put((byte) maxUsers);
        payloadBuffer.putInt((int) activationDeadlineSec);
        byte[] payloadBytes = payloadBuffer.array();

        try {
            Signature sig = Signature.getInstance(SIGNATURE_ALGORITHM);
            sig.initSign(privateKey);
            sig.update(payloadBytes);
            byte[] signatureBytes = sig.sign();

            if (signatureBytes.length != ED25519_SIGNATURE_LENGTH) {
                throw new IllegalStateException(
                        "Signature Ed25519 de taille inattendue : " + signatureBytes.length);
            }

            byte[] tokenBytes = new byte[payloadBytes.length + signatureBytes.length];
            System.arraycopy(payloadBytes, 0, tokenBytes, 0, payloadBytes.length);
            System.arraycopy(signatureBytes, 0, tokenBytes, payloadBytes.length, signatureBytes.length);

            String rawKey = encodeBase32(tokenBytes);
            String formattedKey = formatKey(rawKey);

            LicenseResponseDTO response = new LicenseResponseDTO();
            response.setLicenseKey(formattedKey);
            response.setTaxpayerIfu(taxpayer.getIfu());
            response.setTaxpayerName(taxpayer.getTradeName());
            response.setExpiryDate(createDTO.getExpiryDate());
            response.setMaxUsers(maxUsers);

            log.info("Licence émise (Ed25519 + Base32, UTC, non persistée) : "
                            + "IFU={} deadline={} fenêtre={}h longueur_brute={} longueur_affichée={}",
                    taxpayer.getIfu(), deadlineInstant, ACTIVATION_WINDOW_HOURS,
                    rawKey.length(), formattedKey.length());
            return response;
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur lors de la génération de la signature", e);
        }
    }

    @Transactional
    public LicenseResponseDTO activateLicense(LicenseActivationDTO activationDTO) {
        String sanitized = sanitizeLicenseKey(activationDTO.getLicenseKey());
        if (sanitized.isEmpty()) {
            throw new IllegalArgumentException("Clé vide");
        }

        byte[] tokenBytes = decodeBase32(sanitized);
        if (tokenBytes.length <= ED25519_SIGNATURE_LENGTH) {
            throw new IllegalArgumentException("Token invalide : trop court");
        }

        int payloadLength = tokenBytes.length - ED25519_SIGNATURE_LENGTH;
        byte[] payloadBytes = Arrays.copyOfRange(tokenBytes, 0, payloadLength);
        byte[] signatureBytes = Arrays.copyOfRange(tokenBytes, payloadLength, tokenBytes.length);

        try {
            Signature sig = Signature.getInstance(SIGNATURE_ALGORITHM);
            sig.initVerify(publicKey);
            sig.update(payloadBytes);
            if (!sig.verify(signatureBytes)) {
                throw new SecurityException("Signature invalide – licence corrompue");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur interne lors de la vérification de signature", e);
        }

        LicensePayload payload = decodePayload(payloadBytes);

        log.info("Tentative d'activation (UTC) : IFU={} deadline={} now={}",
                payload.getIfu(), payload.getActivationDeadline(), Instant.now());

        if (payload.getActivationDeadline() != null
                && Instant.now().isAfter(payload.getActivationDeadline())) {
            throw new IllegalStateException(
                    "Délai d'activation dépassé (" + ACTIVATION_WINDOW_HOURS
                            + "h). La licence est désormais inutilisable.");
        }

        if (payload.getExp().isBefore(LocalDate.now())) {
            throw new IllegalStateException("La licence a expiré");
        }
        if (licenseRepository.existsByLicenseKey(sanitized)) {
            throw new IllegalStateException("Cette licence est déjà activée");
        }

        Taxpayer taxpayer = taxpayerRepository.findByIfu(payload.getIfu())
                .orElseThrow(() -> new EntityNotFoundException(TAXPAYER_NOT_FOUND_BY_IFU + payload.getIfu()));

        LicenseEntity entity = LicenseEntity.builder()
                .licenseKey(sanitized)
                .signature(encodeBase32(signatureBytes))
                .expiryDate(payload.getExp())
                .maxUsers(payload.getMax())
                .taxpayerIfu(payload.getIfu())
                .taxpayerName(taxpayer.getTradeName())
                .build();

        entity = licenseRepository.save(entity);
        log.info("Licence activée avec succès (UTC) : IFU={} licenseId={} expiresAt={}",
                entity.getTaxpayerIfu(), entity.getId(), entity.getExpiryDate());
        return mapToResponse(entity);
    }

    @Transactional(readOnly = true)
    public Page<LicenseResponseDTO> getAllLicenses(Specification<LicenseEntity> spec, Pageable pageable) {
        return licenseRepository.findAll(spec, pageable).map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public LicenseResponseDTO getLicenseById(UUID id) {
        LicenseEntity entity = licenseRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_NOT_FOUND + id));
        return mapToResponse(entity);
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
        String sanitized = sanitizeLicenseKey(licenseKey);
        if (sanitized.isEmpty()) {
            throw new IllegalArgumentException("Clé vide");
        }

        byte[] tokenBytes = decodeBase32(sanitized);
        if (tokenBytes.length <= ED25519_SIGNATURE_LENGTH) {
            throw new IllegalArgumentException("Token invalide : trop court");
        }

        int payloadLength = tokenBytes.length - ED25519_SIGNATURE_LENGTH;
        byte[] payloadBytes = Arrays.copyOfRange(tokenBytes, 0, payloadLength);
        byte[] signatureBytes = Arrays.copyOfRange(tokenBytes, payloadLength, tokenBytes.length);

        try {
            Signature sig = Signature.getInstance(SIGNATURE_ALGORITHM);
            sig.initVerify(publicKey);
            sig.update(payloadBytes);
            if (!sig.verify(signatureBytes)) {
                throw new SecurityException("Signature invalide – licence corrompue");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException | SignatureException e) {
            throw new IllegalStateException("Erreur interne lors de la vérification de signature", e);
        }

        return decodePayload(payloadBytes);
    }

    public LicensePayload verifyLicense(String licenseKey, PublicKey publicKey) {
        return verifyLicense(licenseKey);
    }

    // ==================================================================
    // DÉCODAGE DU PAYLOAD
    // ==================================================================

    private LicensePayload decodePayload(byte[] payloadBytes) {
        ByteBuffer buffer = ByteBuffer.wrap(payloadBytes);
        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("Payload invalide");
        }

        int version = buffer.get() & 0xFF;
        if (version != (PAYLOAD_VERSION_V2 & 0xFF)) {
            throw new IllegalArgumentException("Version de payload non supportée : " + version);
        }

        if (buffer.remaining() < 1) {
            throw new IllegalArgumentException("Payload v2 invalide");
        }
        int ifuLength = buffer.get() & 0xFF;
        if (ifuLength > buffer.remaining()) {
            throw new IllegalArgumentException("Payload invalide : ifuLength dépasse la taille");
        }
        byte[] ifuBytes = new byte[ifuLength];
        buffer.get(ifuBytes);
        String ifu = new String(ifuBytes, StandardCharsets.UTF_8);

        if (buffer.remaining() < 3) {
            throw new IllegalArgumentException("Payload invalide : métadonnées manquantes");
        }
        int days = buffer.getShort() & 0xFFFF;
        LocalDate expiryDate = EPOCH.plusDays(days);
        int maxUsers = buffer.get() & 0xFF;

        if (buffer.remaining() < 4) {
            throw new IllegalArgumentException("Payload invalide : deadline manquante");
        }
        long deadlineSec = Integer.toUnsignedLong(buffer.getInt());
        Instant activationDeadline = Instant.ofEpochSecond(deadlineSec);

        return new LicensePayload(
                null,
                ifu,
                null,
                PRODUCT_ID,
                expiryDate,
                maxUsers,
                activationDeadline
        );
    }

    // ==================================================================
    // CHARGEMENT DES CLÉS (Ed25519)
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
        KeyFactory keyFactory = KeyFactory.getInstance(SIGNATURE_ALGORITHM);
        return keyFactory.generatePrivate(keySpec);
    }

    private PublicKey loadPublicKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String content = keyPEM
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(content);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance(SIGNATURE_ALGORITHM);
        return keyFactory.generatePublic(keySpec);
    }

    // ==================================================================
    // MAPPING
    // ==================================================================

    private LicenseResponseDTO mapToResponse(LicenseEntity entity) {
        LicenseResponseDTO dto = modelMapper.map(entity, LicenseResponseDTO.class);
        dto.setLicenseKey(formatKey(entity.getLicenseKey()));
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
        private Instant activationDeadline;
    }

    // ==================================================================
    // UTILITAIRES BASE32 ET FORMATAGE
    // ==================================================================

    private String encodeBase32(byte[] data) {
        if (data == null || data.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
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
        if (input == null || input.isEmpty()) {
            throw new IllegalArgumentException("Clé vide");
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream((input.length() * 5) / 8);
        int buffer = 0;
        int bitsLeft = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            int value = (c < 256) ? BASE32_DECODE_TABLE[c] : -1;
            if (value < 0) {
                throw new IllegalArgumentException(
                        "Clé Base32 invalide : caractère '" + c + "' (position " + i + ")");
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
        if (rawBase32 == null || rawBase32.isEmpty()) {
            return "";
        }
        String clean = rawBase32.replaceAll(SANITIZE_PATTERN, "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(clean.length() + clean.length() / GROUP_SIZE);
        for (int i = 0; i < clean.length(); i++) {
            if (i > 0 && i % GROUP_SIZE == 0) {
                sb.append(GROUP_SEPARATOR);
            }
            sb.append(clean.charAt(i));
        }
        return sb.toString();
    }

    private String sanitizeLicenseKey(String rawKey) {
        if (rawKey == null) {
            return "";
        }
        String cleaned = rawKey.replaceAll(SANITIZE_PATTERN, "");
        return cleaned.toUpperCase(Locale.ROOT);
    }
}
