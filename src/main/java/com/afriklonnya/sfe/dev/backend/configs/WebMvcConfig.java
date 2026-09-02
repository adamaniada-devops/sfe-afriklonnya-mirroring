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
                        // 1. If the requested static file exists, serve it
                        Resource requestedResource = location.createRelative(resourcePath);
                        if (requestedResource.exists() && requestedResource.isReadable()) {
                            return requestedResource;
                        }
                        // 2. Exclude API calls (do not forward to index.html)
                        if (resourcePath.startsWith("v") ||
                            resourcePath.startsWith("api-") ||
                            resourcePath.startsWith("actuator") ||
                            resourcePath.startsWith("swagger") ||
                            resourcePath.startsWith("webjars") ||
                            resourcePath.startsWith("error")) {
                            return null;
                        }
                        // 3. For frontend routes, return index.html
                        return new ClassPathResource("/static/dist/index.html");
                    }
                });
    }
}
