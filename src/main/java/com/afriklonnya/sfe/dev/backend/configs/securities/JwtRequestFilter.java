package com.afriklonnya.sfe.dev.backend.configs.securities;

import com.afriklonnya.sfe.dev.backend.advice.GlobalExceptionHandler.ErrorResponse;
import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import com.afriklonnya.sfe.dev.backend.services.v1.LicenseAccessService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;

@Slf4j
@Component
public class JwtRequestFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final UserDetailsService userDetailsService;
    private final JwtUtil jwtUtil;
    private final LicenseAccessService licenseAccessService;
    private final ObjectMapper objectMapper;

    public JwtRequestFilter(
            UserDetailsService userDetailsService,
            JwtUtil jwtUtil,
            LicenseAccessService licenseAccessService,
            ObjectMapper objectMapper) {
        this.userDetailsService = userDetailsService;
        this.jwtUtil = jwtUtil;
        this.licenseAccessService = licenseAccessService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        // Ignorer les requêtes transférées internes
        if (request.getAttribute("jakarta.servlet.forward.request_uri") != null) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String jwtToken = authHeader.substring(BEARER_PREFIX.length());
            try {
                String username = jwtUtil.extractUsername(jwtToken);
                if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    UserDetails userDetails = userDetailsService.loadUserByUsername(username);
                    if (userDetails instanceof UserPrincipal principal
                            && principal.getTaxpayerId() != null
                            && !licenseAccessService.hasValidLicense(
                                    principal.getTaxpayerId(), principal.getTaxpayerIfu())) {
                        response.setStatus(HttpStatus.FORBIDDEN.value());
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        ErrorResponse error = new ErrorResponse(
                                HttpStatus.FORBIDDEN.value(),
                                "Licence invalide",
                                "Aucune licence valide n'a été trouvée pour votre organisation. "
                                        + "Veuillez activer ou renouveler votre licence.",
                                request.getMethod() + " " + request.getRequestURI());
                        response.getWriter().write(objectMapper.writeValueAsString(error));
                        return;
                    }

                    if (jwtUtil.validateToken(jwtToken, userDetails)) {
                        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                                userDetails, null, userDetails.getAuthorities());
                        authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authToken);
                        log.debug("Authentification réussie pour l'utilisateur: {}", username);
                    }
                }
            } catch (Exception e) {
                log.debug("Échec du traitement du token JWT: {}", e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }
}
