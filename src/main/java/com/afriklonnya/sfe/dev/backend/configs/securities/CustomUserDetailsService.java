package com.afriklonnya.sfe.dev.backend.configs.securities;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.afriklonnya.sfe.dev.backend.entities.Taxpayer;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;

import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        // 1. Récupération de l'entité
        User user = userRepository.findByIdentifier(identifier)
                .orElseThrow(() -> new UsernameNotFoundException(
                        String.format("Aucun utilisateur trouvé avec l'identifiant : %s", identifier)
                ));

        // 2. Vérification du statut actif
        if (Boolean.FALSE.equals(user.getActive())) {
            throw new DisabledException("Le compte de l'utilisateur est désactivé");
        }

        return createUserDetails(user);
    }

    @Transactional(readOnly = true)
    public UserDetails loadUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UsernameNotFoundException(
                        String.format("Aucun utilisateur trouvé avec l'ID : %s", id)
                ));

        if (Boolean.FALSE.equals(user.getActive())) {
            throw new DisabledException("Le compte de l'utilisateur est désactivé");
        }

        return createUserDetails(user);
    }

    private UserDetails createUserDetails(User user) {
        // 3. Gestion des Permissions (ManyToOne : User -> Profile -> Permissions)
        Set<GrantedAuthority> authorities;

        // CORRECTION ICI : Accès au profil unique au lieu d'une liste
        if (user.getProfile() != null && user.getProfile().getPermissions() != null) {
            authorities = user.getProfile().getPermissions().stream()
                    .map(permission -> new SimpleGrantedAuthority(permission.getName()))
                    .collect(Collectors.toSet());
        } else {
            authorities = Collections.emptySet();
        }

        // 4. Retourne le UserPrincipal
        return new UserPrincipal(
                user.getUsername(),
                user.getPassword(),
                Boolean.TRUE.equals(user.getActive()), // enabled
                true, // accountNonExpired
                true, // credentialsNonExpired
                true, // accountNonLocked
                authorities,
                user.getId(),
                user.getEmail(),
                user.getPhone(),
                getTaxpayerId(user),
                getTaxpayerIfu(user)
        );
    }

    private UUID getTaxpayerId(User user) {
        if (user.getProfile() == null) {
            return null;
        }
        Taxpayer taxpayer = user.getProfile().getTaxpayer();
        return taxpayer == null ? null : taxpayer.getId();
    }

    private String getTaxpayerIfu(User user) {
        if (user.getProfile() == null || user.getProfile().getTaxpayer() == null) {
            return null;
        }
        return user.getProfile().getTaxpayer().getIfu();
    }

    /**
     * Classe interne pour étendre le User de Spring Security.
     */
    @Getter 
    public static class UserPrincipal extends org.springframework.security.core.userdetails.User {

        private final UUID id;
        private final String email;
        private final String accountNumber;
        private final UUID taxpayerId;
        private final String taxpayerIfu;

        public UserPrincipal(
                String username,
                String password,
                boolean enabled,
                boolean accountNonExpired,
                boolean credentialsNonExpired,
                boolean accountNonLocked,
                Collection<? extends GrantedAuthority> authorities,
                UUID id,
                String email,
                String accountNumber,
                UUID taxpayerId,
                String taxpayerIfu) {

            super(username, password, enabled, accountNonExpired, credentialsNonExpired, accountNonLocked, authorities);
            this.id = id;
            this.email = email;
            this.accountNumber = accountNumber;
            this.taxpayerId = taxpayerId;
            this.taxpayerIfu = taxpayerIfu;
        }
    }
}
