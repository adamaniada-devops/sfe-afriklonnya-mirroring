package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.configs.securities.JwtUtil;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.LicenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LicenseAccessService {

    private final LicenseRepository licenseRepository;
    private final JwtUtil jwtUtil;

    public boolean hasValidLicense(User user) {
        Profile profile = user.getProfile();
        if (profile == null || profile.getTaxpayer() == null) {
            return true;
        }

        Taxpayer taxpayer = profile.getTaxpayer();
        return hasValidLicense(taxpayer.getId(), taxpayer.getIfu());
    }

    public boolean hasValidLicense(UUID taxpayerId, String taxpayerIfu) {
        boolean hasValidLicense = !licenseRepository
                .findValidLicensesByTaxpayerIfu(taxpayerIfu, LocalDate.now())
                .isEmpty();

        if (!hasValidLicense) {
            jwtUtil.revokeAllTokensForTaxpayer(taxpayerId);
        }
        return hasValidLicense;
    }

    public void ensureUserHasValidLicense(User user) {
        if (!hasValidLicense(user)) {
            String taxpayerName = user.getProfile().getTaxpayer().getTradeName();
            throw new LicenseRequiredException(
                    "Aucune licence valide n'a été trouvée pour votre organisation " + taxpayerName
                            + ". Veuillez activer ou renouveler votre licence.");
        }
    }
}
