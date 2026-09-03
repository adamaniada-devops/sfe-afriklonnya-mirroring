package com.afriklonnya.sfe.dev.backend.configs;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * Configuration Spring MVC pour la gestion des ressources statiques du frontend Vue.js.
 * 
 * <p>Cette classe sert les fichiers statiques depuis le répertoire {@code classpath:/static/dist/}
 * (où le build du frontend est copié). Elle implémente également le mécanisme de fallback SPA :
 * lorsqu'une requête GET ne correspond pas à un fichier statique existant et n'est pas une API,
 * elle renvoie {@code index.html} afin que Vue Router puisse gérer la route côté client.</p>
 * 
 * <p>Les préfixes réservés aux API (comme {@code /v}, {@code /api-}, {@code /actuator}, etc.)
 * sont exclus du fallback pour éviter de renvoyer du HTML au lieu de JSON.</p>
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(@NonNull ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/dist/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    @Nullable
                    protected Resource getResource(@NonNull String resourcePath, @NonNull Resource location) throws IOException {
                        // 1. Si le fichier statique demandé existe, on le sert directement.
                        Resource requestedResource = location.createRelative(resourcePath);
                        if (requestedResource.exists() && requestedResource.isReadable()) {
                            return requestedResource;
                        }
                        // 2. On exclut les appels API (on ne les redirige pas vers index.html).
                        if (resourcePath.startsWith("v") ||
                            resourcePath.startsWith("api-") ||
                            resourcePath.startsWith("actuator") ||
                            resourcePath.startsWith("swagger") ||
                            resourcePath.startsWith("webjars") ||
                            resourcePath.startsWith("error")) {
                            return null;
                        }
                        // 3. Pour les routes frontend (SPA), on renvoie index.html.
                        return new ClassPathResource("/static/dist/index.html");
                    }
                });
    }
}
