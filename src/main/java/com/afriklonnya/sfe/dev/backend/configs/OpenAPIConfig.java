package com.afriklonnya.sfe.dev.backend.configs;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Configuration
public class OpenAPIConfig {

        private static final String SECURITY_SCHEME_NAME = "JWT";
        private static final String SECURITY_SCHEME = "bearer";
        private static final Contact GLOBAL_CONTACT = new Contact()
                .name("Support Technique SFE Afrik Lonnya")
                .email("support@afriklonnya.com")
                .url("https://support.afriklonnya.com");

        private static final String API_TITLE = "Afrik Lonnya SFE API";
        private static final String API_DESCRIPTION = "Documentation complète des APIs Afrik Lonnya";
        private static final String API_VERSION_PLATFORM = "3.4.0";

        @Value("${server.port:8099}")
        private int serverPort;

        @Value("${openapi.servers.local.description:Environnement Local}")
        private String localServerDescription;

        @Value("${openapi.servers.prod.url:https://sfe.afriklonnya.kalu-ai.com}")
        private String prodServerUrl;

        @Value("${openapi.servers.prod.description:Environnement de Production}")
        private String prodServerDescription;

        // --- Configuration globale OpenAPI ---

        @Bean
        public OpenAPI customOpenAPI() {
                return new OpenAPI()
                        .components(createSecurityComponents())
                        .servers(createServers())
                        .info(createMainInfo());
        }

        private Components createSecurityComponents() {
                return new Components()
                        .addSecuritySchemes(
                                SECURITY_SCHEME_NAME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme(SECURITY_SCHEME)
                                        .bearerFormat("JWT"));
        }

        private List<Server> createServers() {
                return Arrays.asList(
                        new Server()
                                .url("http://localhost:" + serverPort)
                                .description(localServerDescription),
                        new Server()
                                .url(prodServerUrl)
                                .description(prodServerDescription));
        }

        private Info createMainInfo() {
                return new Info()
                        .title(API_TITLE)
                        .version(API_VERSION_PLATFORM)
                        .description(API_DESCRIPTION)
                        .contact(GLOBAL_CONTACT);
        }

        // --- Configuration des Groupes d'API (chaque groupe est un bean distinct) ---

        private record ApiGroupConfig(
                String id,
                String displayName,
                Set<String> paths,
                String version,
                String description,
                boolean requireJwt) {
                public ApiGroupConfig {
                if (paths == null || paths.isEmpty()) {
                        throw new IllegalArgumentException("Paths must not be empty");
                }
                }
        }

        private static final List<ApiGroupConfig> API_GROUPS = List.of(
                new ApiGroupConfig(
                        "public-apis",
                        "APIs Publiques (Non Autorisées)",
                        Set.of("/public/**", "/v*/public/**"),
                        API_VERSION_PLATFORM,
                        "Endpoints ne nécessitant aucune authentification (e.g., santé, infos publiques).",
                        false),
                new ApiGroupConfig(
                        "auth-apis",
                        "APIs d'Authentification",
                        Set.of("/v*/auth/**"),
                        API_VERSION_PLATFORM,
                        "Endpoints pour la connexion, l'enregistrement et la réinitialisation de mot de passe.",
                        false),
                new ApiGroupConfig(
                        "api-v1",
                        "Version 1 (Stable)",
                        Set.of("/v1/**"),
                        "1.3.2",
                        "Version stable de l'API v1 nécessitant un JWT.",
                        true),
                new ApiGroupConfig(
                        "api-v2",
                        "Version 2 (Bêta)",
                        Set.of("/v2/**"),
                        "2.0.0-beta",
                        "Version expérimentale v2 nécessitant un JWT.",
                        true)
        );

        /**
         * Crée un bean GroupedOpenApi pour chaque configuration.
         * SpringDoc détectera automatiquement chaque bean individuel.
         */
        @Bean
        public GroupedOpenApi publicApis() {
                return buildGroupedApi(API_GROUPS.get(0));
        }

        @Bean
        public GroupedOpenApi authApis() {
                return buildGroupedApi(API_GROUPS.get(1));
        }

        @Bean
        public GroupedOpenApi apiV1() {
                return buildGroupedApi(API_GROUPS.get(2));
        }

        @Bean
        public GroupedOpenApi apiV2() {
                return buildGroupedApi(API_GROUPS.get(3));
        }

        private GroupedOpenApi buildGroupedApi(ApiGroupConfig config) {
                Info groupInfo = createMainInfo()
                        .title(config.displayName())
                        .version(config.version())
                        .description(config.description());

                GroupedOpenApi.Builder builder = GroupedOpenApi.builder()
                        .group(config.id())
                        .displayName(config.displayName())
                        .pathsToMatch(config.paths().toArray(String[]::new))
                        .addOpenApiCustomizer(openApi -> {
                        openApi.info(groupInfo);
                        if (config.requireJwt()) {
                                openApi.addSecurityItem(
                                        new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
                        }
                        });
                return builder.build();
        }
}
