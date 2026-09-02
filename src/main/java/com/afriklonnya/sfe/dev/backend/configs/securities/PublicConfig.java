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

        // API endpoints (prefix /v*)  → correction : suppression de "/api"
        add("/v*/auth/**", null);
        add("/v*/public/**", null);

        // --- 2. GET ONLY ---
        add("/v*/files/*", HttpMethod.GET);
        add("/v*/roles", HttpMethod.GET);
        add("/v*/bonuses", HttpMethod.GET);
        add("/v*/countries", HttpMethod.GET);
        add("/v*/countries/currencies", HttpMethod.GET);
        add("/v*/promotions", HttpMethod.GET);
        add("/v*/sports", HttpMethod.GET);
        add("/v*/update-check-results/latest", HttpMethod.GET);

        // --- 3. WEBSOCKETS & SIGNALING ---
        add("/v*/ws-notifications/**", null);
        add("/v*/signaling/**", null);

        // --- 4. WEBHOOKS (GET & POST) ---
        add("/v*/whatsapp/webhook/**", HttpMethod.GET);
        add("/v*/whatsapp/webhook/**", HttpMethod.POST);
    }

    private void add(String path, HttpMethod httpMethod) {
        publicPaths.add(new PublicPath(path, httpMethod));
    }

    public List<PublicPath> getAllPublicPaths() {
        return Collections.unmodifiableList(publicPaths);
    }
}
