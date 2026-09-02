package com.afriklonnya.sfe.dev.backend;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Enumeration;
import java.util.Optional;

@SpringBootApplication
@Slf4j
@RequiredArgsConstructor
@EnableScheduling
@EnableAsync
@EnableJpaAuditing
public class Application {

    private static final String DEFAULT_CONTEXT_PATH = "/";
    private static final String LOCALHOST = "localhost";
    private static final String HTTP_PROTOCOL = "http";
    private static final String HTTPS_PROTOCOL = "https";
    private static final String SWAGGER_PATH = "swagger-ui/index.html";

    public static void main(String[] args) {
        // Charger les variables d'environnement depuis le fichier .env
        try {
            io.github.cdimascio.dotenv.Dotenv dotenv = io.github.cdimascio.dotenv.Dotenv.configure()
                    .ignoreIfMissing()
                    .load();
            dotenv.entries().forEach(entry -> {
                if (System.getenv(entry.getKey()) == null && System.getProperty(entry.getKey()) == null) {
                    System.setProperty(entry.getKey(), entry.getValue());
                }
            });
        } catch (Exception e) {
            System.err.println("Impossible de charger le fichier .env : " + e.getMessage());
        }
        SpringApplication.run(Application.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        Environment env = event.getApplicationContext().getEnvironment();
        logApplicationStartup(env, event.getTimeTaken().toMillis());
    }

    @EventListener(ApplicationFailedEvent.class)
    public void onApplicationFailed(ApplicationFailedEvent event) {
        log.error("Application failed to start: {}", event.getException().getMessage(), event.getException());
    }

    private void logApplicationStartup(Environment env, long startTime) {
        String protocol = Optional.ofNullable(env.getProperty("server.ssl.key-store"))
                .map(key -> HTTPS_PROTOCOL)
                .orElse(HTTP_PROTOCOL);
        String serverPort = Optional.ofNullable(env.getProperty("server.port")).orElse("8086");
        String contextPath = Optional.ofNullable(env.getProperty("server.servlet.context-path"))
                .filter(path -> !path.isBlank())
                .orElse(DEFAULT_CONTEXT_PATH);

        if (contextPath.endsWith("/")) {
            contextPath = contextPath.substring(0, contextPath.length() - 1);
        }

        String baseUrlFormat = "%s://%s:%s%s";
        String hostAddress = getHostAddress();

        String localUrl = String.format(baseUrlFormat, protocol, LOCALHOST, serverPort, contextPath);
        String externalUrl = String.format(baseUrlFormat, protocol, hostAddress, serverPort, contextPath);

        String localSwaggerUrl = localUrl + "/" + SWAGGER_PATH;
        String externalSwaggerUrl = externalUrl + "/" + SWAGGER_PATH;

        log.info("""
                ----------------------------------------------------------
                \tApplication '{}' started in {} ms
                \tLocal URL: \t{}
                \tLocal Swagger URL: \t{}
                \tExternal URL: \t{}
                \tExternal Swagger URL: \t{}
                \tProfiles: \t{}
                ----------------------------------------------------------""",
                env.getProperty("spring.application.name", "N/A"),
                startTime,
                localUrl,
                localSwaggerUrl,
                externalUrl,
                externalSwaggerUrl,
                String.join(", ", env.getActiveProfiles()));
    }

    private String getHostAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (iface.isLoopback() || !iface.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (SocketException e) {
            log.warn("Erreur lors de la récupération de l'adresse IP : {}", e.getMessage());
        }
        return LOCALHOST;
    }
}
