package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO;
import com.afriklonnya.sfe.dev.backend.dtos.ElectronicJournalDTO.ElectronicJournalResponseDTO;
import com.afriklonnya.sfe.dev.backend.entities.ElectronicJournal;
import com.afriklonnya.sfe.dev.backend.repositories.ElectronicJournalRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityNotFoundException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ElectronicJournalV1Service {

    private static final String JOURNAL_ENTRY_NOT_FOUND = "Entrée journal introuvable avec l'id : ";
    private static final String SHA_256 = "SHA-256";

    private final ElectronicJournalRepository journalRepository;
    private final ObjectMapper objectMapper;

    // ---------- Méthode utilitaire pour SHA-256 ----------
    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] hash = digest.digest(bytes);
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    // ---------- Écriture (append-only) ----------

    @Async
    @Transactional
    public void logEventAsync(ElectronicJournalDTO.EventContext context) {
        try {
            ElectronicJournal entry = buildJournalEntry(context);
            journalRepository.save(entry);
            log.debug("Journal électronique (ASYNC) enregistré pour {}", context.getEventType());
        } catch (Exception e) {
            log.error("Échec d'écriture async dans le journal : {}", e.getMessage(), e);
            throw new IllegalStateException("Impossible d'écrire dans le journal électronique", e);
        }
    }

    @Transactional
    public void logEventSync(ElectronicJournalDTO.EventContext context) {
        try {
            ElectronicJournal entry = buildJournalEntry(context);
            journalRepository.save(entry);
            log.debug("Journal électronique (SYNC) enregistré pour {}", context.getEventType());
        } catch (Exception e) {
            log.error("Échec d'écriture sync dans le journal : {}", e.getMessage(), e);
            throw new IllegalStateException("Impossible d'écrire dans le journal électronique", e);
        }
    }

    private ElectronicJournal buildJournalEntry(ElectronicJournalDTO.EventContext context) throws Exception {
        // Sérialisation du snapshot
        ObjectMapper mapper = objectMapper.copy();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        String snapshotJson = mapper.writeValueAsString(context.getSnapshot());

        // Chaînage cryptographique (SHA-256)
        String previousHash = journalRepository.findTopByOrderByEventTimestampDesc()
                .map(ElectronicJournal::getCurrentHash)
                .orElse("GENESIS");
        String raw = previousHash + snapshotJson + Instant.now().toString();
        String currentHash = sha256Hex(raw.getBytes());

        return ElectronicJournal.builder()
                .userId(context.getUserId())
                .eventType(context.getEventType())
                .entityType(context.getEntityType())
                .entityId(context.getEntityId())
                .dataSnapshot(snapshotJson)
                .invoiceNumber(context.getInvoiceNumber())
                .securityHash(context.getSecurityHash())
                .sourceIp(context.getSourceIp())
                .additionalInfo(context.getAdditionalInfo())
                .previousHash(previousHash)
                .currentHash(currentHash)
                .build();
    }

    // ---------- Consultation ----------

    @Transactional(readOnly = true)
    public Page<ElectronicJournalResponseDTO> getAllJournalEntries(
            Specification<ElectronicJournal> spec,
            Pageable pageable
    ) {
        Specification<ElectronicJournal> nonNullSpec = spec != null ? spec : Specification.where(null);
        Pageable nonNullPageable = pageable != null ? pageable : Pageable.unpaged();
        return journalRepository.findAll(nonNullSpec, nonNullPageable)
                .map(this::toResponseDto);
    }

    @Transactional(readOnly = true)
    public ElectronicJournalDTO.ElectronicJournalDetailDTO getJournalEntryById(UUID id) {
        ElectronicJournal entry = journalRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(JOURNAL_ENTRY_NOT_FOUND + id));
        return toDetailDto(entry);
    }

    // ---------- Vérification d'intégrité ----------

    @Transactional(readOnly = true)
    public boolean verifyChainIntegrity() {
        List<ElectronicJournal> allEntries = journalRepository.findAllByOrderByEventTimestampAsc();
        if (allEntries.isEmpty()) {
            return true;
        }
        String expectedPrevious = "GENESIS";
        for (ElectronicJournal entry : allEntries) {
            if (!entry.getPreviousHash().equals(expectedPrevious)) {
                log.error("Faille d'intégrité : précédent hash ne correspond pas pour l'entrée {}", entry.getId());
                return false;
            }
            String raw = entry.getPreviousHash() + entry.getDataSnapshot() + entry.getEventTimestamp().toString();
            String calculated = sha256Hex(raw.getBytes());
            if (!calculated.equals(entry.getCurrentHash())) {
                log.error("Faille d'intégrité : hash courant invalide pour l'entrée {}", entry.getId());
                return false;
            }
            expectedPrevious = entry.getCurrentHash();
        }
        return true;
    }

    // ---------- Mapping ----------

    private ElectronicJournalResponseDTO toResponseDto(ElectronicJournal entry) {
        ElectronicJournalResponseDTO dto = new ElectronicJournalResponseDTO();
        dto.setId(entry.getId());
        dto.setEventTimestamp(entry.getEventTimestamp());
        dto.setUserId(entry.getUserId());
        dto.setEventType(entry.getEventType());
        dto.setEntityType(entry.getEntityType());
        dto.setEntityId(entry.getEntityId());
        dto.setInvoiceNumber(entry.getInvoiceNumber());
        dto.setSecurityHash(entry.getSecurityHash());
        dto.setSourceIp(entry.getSourceIp());
        dto.setAdditionalInfo(entry.getAdditionalInfo());
        dto.setPreviousHash(entry.getPreviousHash());
        dto.setCurrentHash(entry.getCurrentHash());
        dto.setCreatedBy(entry.getCreatedBy());
        dto.setCreatedAt(entry.getCreatedAt());
        dto.setUpdatedBy(entry.getUpdatedBy());
        dto.setUpdatedAt(entry.getUpdatedAt());
        dto.setActive(entry.getActive());
        dto.setVersion(entry.getVersion());
        return dto;
    }

    private ElectronicJournalDTO.ElectronicJournalDetailDTO toDetailDto(ElectronicJournal entry) {
        ElectronicJournalDTO.ElectronicJournalDetailDTO dto = new ElectronicJournalDTO.ElectronicJournalDetailDTO();
        dto.setId(entry.getId());
        dto.setEventTimestamp(entry.getEventTimestamp());
        dto.setUserId(entry.getUserId());
        dto.setEventType(entry.getEventType());
        dto.setEntityType(entry.getEntityType());
        dto.setEntityId(entry.getEntityId());
        dto.setInvoiceNumber(entry.getInvoiceNumber());
        dto.setSecurityHash(entry.getSecurityHash());
        dto.setSourceIp(entry.getSourceIp());
        dto.setAdditionalInfo(entry.getAdditionalInfo());
        dto.setPreviousHash(entry.getPreviousHash());
        dto.setCurrentHash(entry.getCurrentHash());
        dto.setDataSnapshot(entry.getDataSnapshot());
        dto.setCreatedBy(entry.getCreatedBy());
        dto.setCreatedAt(entry.getCreatedAt());
        dto.setUpdatedBy(entry.getUpdatedBy());
        dto.setUpdatedAt(entry.getUpdatedAt());
        dto.setActive(entry.getActive());
        dto.setVersion(entry.getVersion());
        return dto;
    }
}
