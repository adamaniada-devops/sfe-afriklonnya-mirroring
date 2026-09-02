package com.afriklonnya.sfe.dev.backend.configs;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/dist/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        // 1. Si le fichier statique demandé existe, le servir
                        Resource requestedResource = location.createRelative(resourcePath);
                        if (requestedResource.exists() && requestedResource.isReadable()) {
                            return requestedResource;
                        }
                        // 2. Exclure les appels API (ne pas forwarder vers index.html)
                        if (resourcePath.startsWith("v") || 
                            resourcePath.startsWith("api-") || 
                            resourcePath.startsWith("actuator") || 
                            resourcePath.startsWith("swagger") || 
                            resourcePath.startsWith("webjars") || 
                            resourcePath.startsWith("error")) {
                            return null;
                        }
                        // 3. Pour les routes frontend, renvoyer index.html
                        return new ClassPathResource("/static/dist/index.html");
                    }
                });
    }
}
