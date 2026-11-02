package com.afriklonnya.sfe.dev.backend.services;

import com.afriklonnya.sfe.dev.backend.entities.ParameterTableEntry;
import com.afriklonnya.sfe.dev.backend.repositories.ParameterTableEntryRepository;
import com.afriklonnya.sfe.dev.backend.services.v1.ParameterTableService;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Spec SFE §2.35 : une entrée inactive ou absente n'est pas admise sur une facture.
 */
class ParameterTableServiceTest {

    private final ParameterTableEntryRepository repository = mock(ParameterTableEntryRepository.class);
    private final ParameterTableService service = new ParameterTableService(repository);

    @Test
    void codeActif_estAccepte() {
        when(repository.findByTableCodeAndEntryCode(ParameterTableService.COMMENT_LINE, "A"))
                .thenReturn(Optional.of(entry("A", true)));

        service.assertActive(ParameterTableService.COMMENT_LINE, "A", "test");
    }

    @Test
    void codeReserve_estRefuse() {
        when(repository.findByTableCodeAndEntryCode(ParameterTableService.COMMENT_LINE, "C"))
                .thenReturn(Optional.of(entry("C", false)));

        assertThrows(IllegalStateException.class,
                () -> service.assertActive(ParameterTableService.COMMENT_LINE, "C", "test"));
    }

    @Test
    void codeInconnu_estRefuse() {
        when(repository.findByTableCodeAndEntryCode(anyString(), anyString())).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class,
                () -> service.assertActive(ParameterTableService.ITEM_TYPE, "XXX", "test"));
    }

    private static ParameterTableEntry entry(String code, boolean active) {
        ParameterTableEntry e = new ParameterTableEntry();
        e.setEntryCode(code);
        e.setActive(active);
        return e;
    }
}
