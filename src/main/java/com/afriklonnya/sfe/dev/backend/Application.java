package com.afriklonnya.sfe.dev.backend;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Enumeration;
import java.util.Optional;

@SpringBootApplication
@Slf4j
@RequiredArgsConstructor
@EnableScheduling
@EnableAsync
public class Application implements CommandLineRunner {

    private static final String DEFAULT_CONTEXT_PATH = "/";
    private static final String LOCALHOST = "localhost";
    private static final String HTTP_PROTOCOL = "http";
    private static final String HTTPS_PROTOCOL = "https";
    private static final String SWAGGER_PATH = "swagger-ui/index.html";

    private static final String CLOCK_GUARD_MODE_WARN = "warn";
    private static final String CLOCK_GUARD_MODE_STRICT = "strict";
    private static final String CLOCK_GUARD_MODE_OFF = "off";

    /**
     * Comportement si un recul d'horloge est détecté :
     * <ul>
     *   <li>{@code warn}   : log un WARN, démarre quand même (défaut)</li>
     *   <li>{@code strict} : refuse le démarrage (utile pour environnements contrôlés)</li>
     *   <li>{@code off}    : désactive la vérification</li>
     * </ul>
     */
    @Value("${sfe.clock-guard.mode:warn}")
    private String clockGuardMode;

    /** Chemin du fichier mémorisant le dernier timestamp vu (UTC, secondes Unix). */
    @Value("${sfe.clock-guard.file:.sfe/last-seen}")
    private String clockGuardFile;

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

    /**
     * Exécuté avant {@link ApplicationReadyEvent}.
     * Toute exception ici empêche l'application d'être marquée "ready"
     * et déclenche {@link ApplicationFailedEvent}.
     */
    @Override
    public void run(String... args) {
        applyClockGuard();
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

    // ==================================================================
    // ANTI-RECUL D'HORLOGE (mitigation air-gap)
    // ==================================================================

    /**
     * Détecte un recul de l'horloge système entre deux démarrages.
     *
     * <p>Cette vérification ne prétend PAS être infalsifiable (l'utilisateur
     * peut supprimer le fichier), mais elle élimine les tentatives
     * opportunistes de contourner la fenêtre d'activation de 1h des licences.
     * Elle complète la protection cryptographique déjà portée par le token signé.</p>
     */
    private void applyClockGuard() {
        if (CLOCK_GUARD_MODE_OFF.equalsIgnoreCase(clockGuardMode)) {
            log.debug("Clock guard désactivé (sfe.clock-guard.mode=off)");
            return;
        }

        Path guardFile = Paths.get(clockGuardFile).toAbsolutePath().normalize();
        Instant now = Instant.now();

        try {
            if (Files.exists(guardFile)) {
                checkClockRollback(guardFile, now);
            }

            Path parent = guardFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(
                    guardFile,
                    String.valueOf(now.getEpochSecond()),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            log.debug("Clock guard : dernier timestamp enregistré = {}", now);
        } catch (IOException e) {
            log.warn("Clock guard : impossible de lire/écrire {} — {}", guardFile, e.getMessage());
        }
    }

    private void checkClockRollback(Path guardFile, Instant now) throws IOException {
        String content = Files.readString(guardFile).trim();
        if (content.isEmpty()) {
            return;
        }

        long lastSeenSec;
        try {
            lastSeenSec = Long.parseLong(content);
        } catch (NumberFormatException e) {
            log.warn("Clock guard : fichier {} corrompu, réinitialisation", guardFile);
            return;
        }

        Instant lastSeen = Instant.ofEpochSecond(lastSeenSec);
        if (!now.isBefore(lastSeen)) {
            return;
        }

        long driftSec = lastSeen.getEpochSecond() - now.getEpochSecond();
        String msg = String.format(
                "Recul d'horloge détecté : dernière exécution=%s, maintenant=%s (delta=%ds)",
                lastSeen, now, driftSec);

        if (CLOCK_GUARD_MODE_STRICT.equalsIgnoreCase(clockGuardMode)) {
            throw new IllegalStateException("Clock guard (strict) : " + msg);
        }
        log.warn("Clock guard : {}", msg);
    }

    // ==================================================================
    // LOGS DE DÉMARRAGE
    // ==================================================================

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
