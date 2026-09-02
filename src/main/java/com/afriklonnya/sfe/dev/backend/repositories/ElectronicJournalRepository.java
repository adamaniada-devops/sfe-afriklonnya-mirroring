package com.afriklonnya.sfe.dev.backend.repositories;

import com.afriklonnya.sfe.dev.backend.entities.ElectronicJournal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ElectronicJournalRepository extends JpaRepository<ElectronicJournal, UUID>, JpaSpecificationExecutor<ElectronicJournal> {

    // Récupérer la dernière entrée pour le chaînage
    Optional<ElectronicJournal> findTopByOrderByEventTimestampDesc();

    // Ajout de la méthode manquante pour la vérification de la chaîne
    List<ElectronicJournal> findAllByOrderByEventTimestampAsc();
}
