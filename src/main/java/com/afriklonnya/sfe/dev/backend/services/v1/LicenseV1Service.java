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

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Slf4j
public class LicenseV1Service {

    private static final String LICENSE_NOT_FOUND = "Licence introuvable avec l'ID : ";
    private static final String LICENSE_KEY_NOT_FOUND = "Licence introuvable avec la clé : ";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final LicenseRepository licenseRepository;
    private final TaxpayerRepository taxpayerRepository;
    private final ModelMapper modelMapper;
    private final PublicKey publicKey;
    private final PrivateKey privateKey;
    private final boolean privateKeyLoaded;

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
        this.privateKeyLoaded = loadPrivateKey;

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
    public LicenseResponseDTO createLicense(LicenseCreateDTO createDTO) throws Exception {
        if (privateKey == null) {
            throw new IllegalStateException("La clé privée n'est pas chargée. Impossible de générer une licence.");
        }

        // Récupérer le contribuable
        Taxpayer taxpayer = taxpayerRepository.findById(createDTO.getTaxpayerId())
                .orElseThrow(() -> new EntityNotFoundException("Contribuable introuvable avec l'ID : " + createDTO.getTaxpayerId()));

        // Générer une clé aléatoire de 36 caractères (sans tirets)
        String rawKey = generateRandomLicenseKey();

        // Construire l'objet à signer avec les infos du contribuable
        License licenseData = new License();
        licenseData.setLicenseKey(rawKey);
        licenseData.setTaxpayerIfu(taxpayer.getIfu());
        licenseData.setTaxpayerName(taxpayer.getTradeName());
        licenseData.setExpiryDate(createDTO.getExpiryDate());
        licenseData.setMaxUsers(createDTO.getMaxUsers());
        licenseData.setProductId("SFE-AFRIKLONNYA");

        // Signer les données
        String signature = signLicenseData(licenseData);

        // Persister
        LicenseEntity entity = LicenseEntity.builder()
                .licenseKey(rawKey)
                .signature(signature)
                .expiryDate(createDTO.getExpiryDate())
                .maxUsers(createDTO.getMaxUsers())
                .revoked(false)
                .taxpayer(taxpayer)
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
    // MÉTHODES DE LICENCE (génération, signature, vérification)
    // ==================================================================

    private String generateRandomLicenseKey() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder(36);
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 36; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    public String formatLicenseKey(String rawKey) {
        if (rawKey == null || rawKey.length() != 36) {
            throw new IllegalArgumentException("La clé doit comporter exactement 36 caractères");
        }
        return rawKey.replaceAll("(.{6})(?!$)", "$1-");
    }

    private String signLicenseData(License licenseData) throws Exception {
        if (privateKey == null) {
            throw new IllegalStateException("Clé privée non disponible pour signer.");
        }
        byte[] json = OBJECT_MAPPER.writeValueAsBytes(licenseData);

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(json);
        byte[] signatureBytes = sig.sign();

        return Base64.getUrlEncoder().withoutPadding().encodeToString(signatureBytes);
    }

    public License verifyLicense(String formattedKey) throws Exception {
        String rawKey = formattedKey.replace("-", "");
        if (rawKey.length() != 36) {
            throw new IllegalArgumentException("La clé doit comporter 36 caractères alphanumériques");
        }

        LicenseEntity entity = licenseRepository.findByLicenseKey(rawKey)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_KEY_NOT_FOUND + formattedKey));

        // Récupérer le contribuable associé
        Taxpayer taxpayer = entity.getTaxpayer();
        if (taxpayer == null) {
            throw new IllegalStateException("Licence sans contribuable associé");
        }

        License licenseData = new License();
        licenseData.setLicenseKey(entity.getLicenseKey());
        licenseData.setTaxpayerIfu(taxpayer.getIfu());
        licenseData.setTaxpayerName(taxpayer.getTradeName());
        licenseData.setExpiryDate(entity.getExpiryDate());
        licenseData.setMaxUsers(entity.getMaxUsers());
        licenseData.setProductId("SFE-AFRIKLONNYA");

        byte[] json = OBJECT_MAPPER.writeValueAsBytes(licenseData);
        byte[] signatureBytes = Base64.getUrlDecoder().decode(entity.getSignature());

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initVerify(publicKey);
        sig.update(json);
        if (!sig.verify(signatureBytes)) {
            throw new SecurityException("Signature invalide – licence corrompue");
        }

        return licenseData;
    }

    public License verifyLicense(String licenseKey, PublicKey publicKey) throws Exception {
        String rawKey = licenseKey.replace("-", "");
        LicenseEntity entity = licenseRepository.findByLicenseKey(rawKey)
                .orElseThrow(() -> new EntityNotFoundException(LICENSE_KEY_NOT_FOUND + licenseKey));

        Taxpayer taxpayer = entity.getTaxpayer();
        License licenseData = new License();
        licenseData.setLicenseKey(entity.getLicenseKey());
        licenseData.setTaxpayerIfu(taxpayer.getIfu());
        licenseData.setTaxpayerName(taxpayer.getTradeName());
        licenseData.setExpiryDate(entity.getExpiryDate());
        licenseData.setMaxUsers(entity.getMaxUsers());
        licenseData.setProductId("SFE-AFRIKLONNYA");

        byte[] json = OBJECT_MAPPER.writeValueAsBytes(licenseData);
        byte[] signatureBytes = Base64.getUrlDecoder().decode(entity.getSignature());

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initVerify(publicKey);
        sig.update(json);
        if (!sig.verify(signatureBytes)) {
            throw new SecurityException("Signature invalide");
        }
        return licenseData;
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
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePrivate(keySpec);
    }

    private PublicKey loadPublicKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String content = keyPEM
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(content);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(keySpec);
    }

    // ==================================================================
    // MAPPING
    // ==================================================================

    private LicenseResponseDTO mapToResponse(LicenseEntity entity) {
        LicenseResponseDTO dto = modelMapper.map(entity, LicenseResponseDTO.class);
        dto.setLicenseKey(formatLicenseKey(entity.getLicenseKey()));

        Taxpayer taxpayer = entity.getTaxpayer();
        if (taxpayer != null) {
            dto.setTaxpayerId(taxpayer.getId());
            dto.setTaxpayerName(taxpayer.getTradeName());
            dto.setTaxpayerIfu(taxpayer.getIfu());
        }
        return dto;
    }

    // ==================================================================
    // CLASSE LICENCE INTERNE
    // ==================================================================

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class License {
        private String licenseKey;
        private String taxpayerIfu;
        private String taxpayerName;
        private String productId;
        private LocalDate expiryDate;
        private int maxUsers;
    }
}
