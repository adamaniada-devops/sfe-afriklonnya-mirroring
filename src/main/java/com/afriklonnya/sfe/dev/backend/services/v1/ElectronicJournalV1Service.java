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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Service du journal électronique inaltérable (append-only).
 *
 * <p><b>Règle importante</b> : aucune entité JPA ne doit traverser la frontière {@code @Async}.
 * La sérialisation du snapshot et le calcul du chaînage cryptographique sont effectués
 * <b>dans le thread et la transaction de l'appelant</b> (où les proxies Hibernate sont
 * encore attachés), puis seule une structure immuable de primitives est transmise au
 * thread asynchrone.</p>
 *
 * <p><b>Correctif v1.0.2</b> : le {@code eventTimestamp} est désormais figé dans
 * {@link PreparedJournalEntry} et utilisé à la fois pour le calcul du hash
 * <b>et</b> pour la persistance. Sans cela, {@link #verifyChainIntegrity()} renvoyait
 * systématiquement {@code false} car {@code @CreationTimestamp} produisait un instant
 * différent de celui utilisé pour le hash.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ElectronicJournalV1Service {

    private static final String JOURNAL_ENTRY_NOT_FOUND = "Entrée journal introuvable avec l'id : ";
    private static final String SHA_256 = "SHA-256";
    private static final String GENESIS_HASH = "GENESIS";

    private final ElectronicJournalRepository journalRepository;
    private final ObjectMapper objectMapper;

    /**
     * Auto-injection du proxy Spring pour que les appels internes à {@link #persistAsync}
     * passent bien par l'infrastructure AOP ({@code @Async}, {@code @Transactional}).
     */
    @Lazy
    @Autowired
    private ElectronicJournalV1Service self;

    // ══════════════════════════════════════════════════════════════
    // Utilitaire SHA-256
    // ══════════════════════════════════════════════════════════════

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] hash = digest.digest(bytes);
            StringBuilder hexString = new StringBuilder(hash.length * 2);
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

    // ══════════════════════════════════════════════════════════════
    // Écriture (append-only)
    // ══════════════════════════════════════════════════════════════

    /**
     * Point d'entrée public recommandé.
     *
     * <p>Sérialise le snapshot <b>dans le thread appelant</b> — donc dans la transaction
     * appelante, où les proxies Hibernate sont encore attachés — puis délègue la
     * persistance à un thread asynchrone via {@link #persistAsync(PreparedJournalEntry)}.</p>
     *
     * <p><b>Important</b> : cette méthode doit être appelée <b>à l'intérieur</b> d'une
     * transaction (ou au moins d'une session Hibernate ouverte) si le snapshot contient
     * des entités JPA avec des relations lazy.</p>
     */
    @Transactional
    public void logEvent(ElectronicJournalDTO.EventContext context) {
        // Exigence officielle (spec SFE §2.23, arrêté 2025-0047 art. 23) : écriture synchrone dans la
        // transaction appelante. Une écriture asynchrone pouvait échouer sans trace et casser l'ordre
        // du chaînage SHA-256 ; une erreur ici remonte et annule l'opération métier.
        PreparedJournalEntry prepared = prepareEntry(context);
        persist(prepared, "SYNC");
    }

    /**
     * Variante synchrone : utile pour les événements critiques où l'on veut garantir
     * que l'entrée est persistée avant de continuer.
     */
    @Transactional
    public void logEventSync(ElectronicJournalDTO.EventContext context) {
        PreparedJournalEntry prepared = prepareEntry(context);
        persist(prepared, "SYNC");
    }

    /**
     * Conservé pour compatibilité avec l'API existante.
     *
     * @deprecated Utiliser {@link #logEvent(ElectronicJournalDTO.EventContext)} à la place.
     */
    @Deprecated(since = "1.0.1", forRemoval = false)
    public void logEventAsync(ElectronicJournalDTO.EventContext context) {
        logEvent(context);
    }

    /**
     * Écriture asynchrone : reçoit uniquement un conteneur immuable de primitives.
     * Aucune entité JPA ne traverse cette frontière.
     */
    @Async
    @Transactional
    public void persistAsync(PreparedJournalEntry prepared) {
        persist(prepared, "ASYNC");
    }

    /**
     * Persistance effective d'une entrée préparée.
     *
     * @param mode {@code "SYNC"} pour propager les erreurs à l'appelant,
     *             {@code "ASYNC"} pour se contenter de logger.
     */
    private void persist(PreparedJournalEntry prepared, String mode) {
        try {
            ElectronicJournal entry = ElectronicJournal.builder()
                    // ⚠️ NE PAS laisser @CreationTimestamp écraser ce timestamp : il doit
                    //    être identique à celui utilisé pour calculer currentHash.
                    .eventTimestamp(prepared.eventTimestamp())
                    .userId(prepared.userId())
                    .eventType(prepared.eventType())
                    .entityType(prepared.entityType())
                    .entityId(prepared.entityId())
                    .dataSnapshot(prepared.snapshotJson())
                    .invoiceNumber(prepared.invoiceNumber())
                    .securityHash(prepared.securityHash())
                    .sourceIp(prepared.sourceIp())
                    .additionalInfo(prepared.additionalInfo())
                    .previousHash(prepared.previousHash())
                    .currentHash(prepared.currentHash())
                    .build();

            journalRepository.save(entry);
            log.debug("Journal électronique ({}) enregistré pour {}", mode, prepared.eventType());
        } catch (Exception e) {
            log.error("Échec d'écriture {} dans le journal : {}", mode, e.getMessage(), e);
            if ("SYNC".equals(mode)) {
                throw new IllegalStateException("Impossible d'écrire dans le journal électronique", e);
            }
            // En mode ASYNC, on ne propage pas pour ne pas casser le flux appelant.
        }
    }

    /**
     * Prépare tous les champs de l'entrée journal <b>avant</b> de basculer en asynchrone :
     * <ul>
     *   <li>Sérialisation JSON du snapshot (accès aux proxies Hibernate).</li>
     *   <li>Figeage du timestamp qui servira à la fois au hash et à la persistance.</li>
     *   <li>Calcul du chaînage cryptographique (lecture de la dernière entrée + SHA-256).</li>
     * </ul>
     */
    private PreparedJournalEntry prepareEntry(ElectronicJournalDTO.EventContext context) {
        try {
            String snapshotJson = serializeSnapshot(context.getSnapshot());

            // ✅ Timestamp figé : utilisé pour le hash ET pour la persistance
            Instant eventTimestamp = Instant.now();

            String previousHash = journalRepository.findTopByOrderByEventTimestampDesc()
                    .map(ElectronicJournal::getCurrentHash)
                    .orElse(GENESIS_HASH);

            String raw = previousHash + snapshotJson + eventTimestamp;
            String currentHash = sha256Hex(raw.getBytes(StandardCharsets.UTF_8));

            return new PreparedJournalEntry(
                    context.getUserId(),
                    context.getEventType(),
                    context.getEntityType(),
                    context.getEntityId(),
                    snapshotJson,
                    context.getInvoiceNumber(),
                    context.getSecurityHash(),
                    context.getSourceIp(),
                    context.getAdditionalInfo(),
                    previousHash,
                    currentHash,
                    eventTimestamp
            );
        } catch (Exception e) {
            log.error("Échec de préparation de l'entrée journal : {}", e.getMessage(), e);
            throw new IllegalStateException("Impossible de préparer l'entrée du journal électronique", e);
        }
    }

    /**
     * Sérialise un snapshot en JSON. Doit être appelé dans la transaction appelante
     * pour garantir que les proxies Hibernate sont initialisables.
     */
    private String serializeSnapshot(Object snapshot) throws Exception {
        if (snapshot == null) {
            return "null";
        }
        ObjectMapper mapper = objectMapper.copy();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper.writeValueAsString(snapshot);
    }

    // ══════════════════════════════════════════════════════════════
    // Consultation
    // ══════════════════════════════════════════════════════════════

    @Transactional(readOnly = true)
    public Page<ElectronicJournalResponseDTO> getAllJournalEntries(
            Specification<ElectronicJournal> spec,
            Pageable pageable) {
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

    // ══════════════════════════════════════════════════════════════
    // Vérification d'intégrité
    // ══════════════════════════════════════════════════════════════

    /**
     * Recalcule toute la chaîne cryptographique et vérifie que chaque hash correspond.
     *
     * <p><b>Condition de succès</b> : le {@code eventTimestamp} stocké doit être
     * exactement celui utilisé lors du calcul du hash — ce qui est garanti depuis
     * le correctif v1.0.2 (voir {@link PreparedJournalEntry#eventTimestamp()}).</p>
     */
    @Transactional(readOnly = true)
    public boolean verifyChainIntegrity() {
        List<ElectronicJournal> allEntries = journalRepository.findAllByOrderByEventTimestampAsc();
        if (allEntries.isEmpty()) {
            return true;
        }
        String expectedPrevious = GENESIS_HASH;
        for (ElectronicJournal entry : allEntries) {
            if (!entry.getPreviousHash().equals(expectedPrevious)) {
                log.error("Faille d'intégrité : previous_hash ne correspond pas pour l'entrée {}",
                        entry.getId());
                return false;
            }
            String raw = entry.getPreviousHash() + entry.getDataSnapshot() + entry.getEventTimestamp();
            String calculated = sha256Hex(raw.getBytes(StandardCharsets.UTF_8));
            if (!calculated.equals(entry.getCurrentHash())) {
                log.error("Faille d'intégrité : current_hash invalide pour l'entrée {}",
                        entry.getId());
                return false;
            }
            expectedPrevious = entry.getCurrentHash();
        }
        return true;
    }

    // ══════════════════════════════════════════════════════════════
    // Mapping
    // ══════════════════════════════════════════════════════════════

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
        ElectronicJournalDTO.ElectronicJournalDetailDTO dto =
                new ElectronicJournalDTO.ElectronicJournalDetailDTO();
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

    // ══════════════════════════════════════════════════════════════
    // Conteneur immuable
    // ══════════════════════════════════════════════════════════════

    /**
     * Structure immuable contenant <b>uniquement</b> des primitives / String / UUID /
     * Instant, sûre à transmettre à un thread {@code @Async}. Aucune entité JPA, aucun
     * proxy Hibernate ne traverse cette frontière.
     *
     * <p>{@code eventTimestamp} est figé ici pour garantir que le timestamp utilisé
     * dans le calcul du hash est exactement celui qui sera persisté (voir le
     * correctif v1.0.2).</p>
     */
    public record PreparedJournalEntry(
            String userId,
            String eventType,
            String entityType,
            UUID entityId,
            String snapshotJson,
            String invoiceNumber,
            String securityHash,
            String sourceIp,
            String additionalInfo,
            String previousHash,
            String currentHash,
            Instant eventTimestamp
    ) {
    }
}
