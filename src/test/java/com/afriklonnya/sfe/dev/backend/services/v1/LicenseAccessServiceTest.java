package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.configs.securities.JwtUtil;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LicenseAccessServiceTest {

    @Mock
    private LicenseRepository licenseRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private User user;

    @Mock
    private Profile profile;

    @Mock
    private Taxpayer taxpayer;

    @InjectMocks
    private LicenseAccessService licenseAccessService;

    @Test
    void rejectsUserWithoutValidLicenseAndInvalidatesTaxpayerSessions() {
        UUID taxpayerId = UUID.randomUUID();
        when(user.getProfile()).thenReturn(profile);
        when(profile.getTaxpayer()).thenReturn(taxpayer);
        when(taxpayer.getId()).thenReturn(taxpayerId);
        when(taxpayer.getIfu()).thenReturn("123456789");
        when(licenseRepository.findValidLicensesByTaxpayerIfu(
                org.mockito.ArgumentMatchers.eq("123456789"),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of());

        assertFalse(licenseAccessService.hasValidLicense(user));

        LicenseRequiredException exception = assertThrows(LicenseRequiredException.class,
                () -> licenseAccessService.ensureUserHasValidLicense(user));
        org.junit.jupiter.api.Assertions.assertTrue(exception.getMessage().contains("renouveler"));
        verify(jwtUtil, times(2)).revokeAllTokensForTaxpayer(taxpayerId);
    }

    @Test
    void allowsGlobalUserWithoutTaxpayer() {
        when(user.getProfile()).thenReturn(null);

        assertTrue(licenseAccessService.hasValidLicense(user));

        verify(licenseRepository, never()).findValidLicensesByTaxpayerIfu(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
        verify(jwtUtil, never()).revokeAllTokensForTaxpayer(org.mockito.ArgumentMatchers.any());
    }
}
