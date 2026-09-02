package com.afriklonnya.sfe.dev.backend.configs.securities;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
public class PublicConfig {

    public record PublicPath(String path, HttpMethod httpMethod) {}

    private final List<PublicPath> publicPaths = new ArrayList<>();

    public PublicConfig() {
        initializePublicPaths();
    }

    private void initializePublicPaths() {
        // --- 0. FRONTEND VUE.JS (Embedded in /static/dist) ---
        add("/", HttpMethod.GET);
        add("/index.html", HttpMethod.GET);
        add("/assets/**", HttpMethod.GET);
        add("/favicon.ico", HttpMethod.GET);

        // --- ACTUATOR PUBLIC (Health check / Liveness / Readiness) ---
        add("/actuator/health", HttpMethod.GET);
        add("/actuator/health/**", HttpMethod.GET);

        // --- 1. GLOBAL (all HTTP methods, httpMethod = null) ---
        add("/error", null);
        add("/error/**", null);
        add("/swagger-ui.html", null);
        add("/swagger-ui/**", null);
        add("/v3/api-docs/**", null);
        add("/api-docs/**", null);

        // API endpoints (prefix /api/v*)
        add("/api/v*/auth/**", null);
        add("/api/v*/public/**", null);

        // --- 2. GET ONLY ---
        add("/api/v*/files/*", HttpMethod.GET);
        add("/api/v*/roles", HttpMethod.GET);
        add("/api/v*/bonuses", HttpMethod.GET);
        add("/api/v*/countries", HttpMethod.GET);
        add("/api/v*/countries/currencies", HttpMethod.GET);
        add("/api/v*/promotions", HttpMethod.GET);
        add("/api/v*/sports", HttpMethod.GET);
        add("/api/v*/update-check-results/latest", HttpMethod.GET);

        // --- 3. WEBSOCKETS & SIGNALING ---
        add("/api/v*/ws-notifications/**", null);
        add("/api/v*/signaling/**", null);

        // --- 4. WEBHOOKS (GET & POST) ---
        add("/api/v*/whatsapp/webhook/**", HttpMethod.GET);
        add("/api/v*/whatsapp/webhook/**", HttpMethod.POST);
    }

    private void add(String path, HttpMethod httpMethod) {
        publicPaths.add(new PublicPath(path, httpMethod));
    }

    public List<PublicPath> getAllPublicPaths() {
        return Collections.unmodifiableList(publicPaths);
    }
}
