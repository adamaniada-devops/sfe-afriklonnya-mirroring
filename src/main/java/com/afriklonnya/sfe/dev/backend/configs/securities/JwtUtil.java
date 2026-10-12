package com.afriklonnya.sfe.dev.backend.configs.securities;

import com.afriklonnya.sfe.dev.backend.configs.securities.CustomUserDetailsService.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.util.FileCopyUtils;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
public class JwtUtil {
    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final long jwtTokenValidity;
    private final RedisTemplate<String, Object> redisTemplate;
    private final int tokenVersion;

    // Redis keys
    private static final String BLACKLIST_KEY = "jwt:blacklist:";
    private static final String USER_TOKENS_KEY = "jwt:user:tokens:";
    private static final String TOKEN_VERSION_KEY = "jwt:version";
    private static final String TAXPAYER_TOKEN_VERSION_KEY = "jwt:taxpayer:version:";

    public JwtUtil(
            @Value("${jwt.private-key}") Resource privateKeyResource,
            @Value("${jwt.public-key}") Resource publicKeyResource,
            @Value("${jwt.token-validity-ms}") long validityMs,
            RedisTemplate<String, Object> redisTemplate) throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {

        // Vérification de l'existence des ressources
        if (!privateKeyResource.exists()) {
            throw new FileNotFoundException("Private key file not found: " + privateKeyResource.getDescription());
        }
        if (!publicKeyResource.exists()) {
            throw new FileNotFoundException("Public key file not found: " + publicKeyResource.getDescription());
        }

        String privateKeyStr = readKey(privateKeyResource);
        String publicKeyStr = readKey(publicKeyResource);

        this.privateKey = loadPrivateKey(privateKeyStr);
        this.publicKey = loadPublicKey(publicKeyStr);
        this.jwtTokenValidity = validityMs;
        this.redisTemplate = redisTemplate;
        this.tokenVersion = initTokenVersion();
    }

    private String readKey(Resource resource) throws IOException {
        try (Reader reader = new InputStreamReader(resource.getInputStream())) {
            return FileCopyUtils.copyToString(reader);
        }
    }

    private PrivateKey loadPrivateKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String privateKeyContent = keyPEM
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(privateKeyContent);
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePrivate(keySpec);
    }

    private PublicKey loadPublicKey(String keyPEM) throws NoSuchAlgorithmException, InvalidKeySpecException {
        String publicKeyContent = keyPEM
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(publicKeyContent);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(decoded);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(keySpec);
    }

    private int initTokenVersion() {
        Integer version = (Integer) redisTemplate.opsForValue().get(TOKEN_VERSION_KEY);
        if (version == null) {
            version = 1;
            redisTemplate.opsForValue().set(TOKEN_VERSION_KEY, version);
        }
        return version;
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private <T> T extractClaim(String token, java.util.function.Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(publicKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String generateToken(UserDetails userDetails) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("ver", tokenVersion);
        if (userDetails instanceof UserPrincipal principal && principal.getTaxpayerId() != null) {
            UUID taxpayerId = principal.getTaxpayerId();
            claims.put("taxpayerId", taxpayerId.toString());
            claims.put("taxpayerTokenVersion", getTaxpayerTokenVersion(taxpayerId));
        }
        return createToken(claims, userDetails.getUsername());
    }

    private String createToken(Map<String, Object> claims, String subject) {
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtTokenValidity))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }

    public void revokeToken(String token) {
        try {
            Date expiration = extractExpiration(token);
            long ttl = Math.max(1, expiration.getTime() - System.currentTimeMillis());
            redisTemplate.opsForValue().set(
                    BLACKLIST_KEY + token,
                    "revoked",
                    ttl,
                    TimeUnit.MILLISECONDS
            );
            String username = extractUsername(token);
            if (username != null) {
                redisTemplate.opsForSet().remove(USER_TOKENS_KEY + username, token);
            }
        } catch (Exception e) {
            // Log l'exception selon votre framework (ex: log.error)
        }
    }

    public boolean isTokenRevoked(String token) {
        Boolean exists = redisTemplate.hasKey(BLACKLIST_KEY + token);
        return Boolean.TRUE.equals(exists);
    }

    public boolean validateToken(String token, UserDetails userDetails) {
        if (isTokenRevoked(token)) {
            return false;
        }
        final String username = extractUsername(token);
        if (username == null || !username.equals(userDetails.getUsername())) {
            return false;
        }
        Claims claims = extractAllClaims(token);
        Integer tokenVer = claims.get("ver", Integer.class);
        if (tokenVer == null || tokenVer < tokenVersion) {
            return false;
        }
        if (userDetails instanceof UserPrincipal principal) {
            UUID taxpayerId = principal.getTaxpayerId();
            String tokenTaxpayerId = claims.get("taxpayerId", String.class);
            if (taxpayerId == null) {
                if (tokenTaxpayerId != null) {
                    return false;
                }
            } else {
                Object tokenTaxpayerVersion = claims.get("taxpayerTokenVersion");
                if (!taxpayerId.toString().equals(tokenTaxpayerId)
                        || !(tokenTaxpayerVersion instanceof Number version)
                        || version.longValue() != getTaxpayerTokenVersion(taxpayerId)) {
                    return false;
                }
            }
        }
        return !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    public void revokeAllTokensForUser(String username) {
        String userKey = USER_TOKENS_KEY + username;
        Set<Object> tokens = redisTemplate.opsForSet().members(userKey);
        if (tokens != null && !tokens.isEmpty()) {
            tokens.forEach(token -> revokeToken((String) token));
        }
        redisTemplate.delete(userKey);
    }

    public void revokeAllTokensForTaxpayer(UUID taxpayerId) {
        redisTemplate.opsForValue().increment(TAXPAYER_TOKEN_VERSION_KEY + taxpayerId);
    }

    private long getTaxpayerTokenVersion(UUID taxpayerId) {
        String key = TAXPAYER_TOKEN_VERSION_KEY + taxpayerId;
        Object version = redisTemplate.opsForValue().get(key);
        if (version == null) {
            redisTemplate.opsForValue().setIfAbsent(key, 0L);
            version = redisTemplate.opsForValue().get(key);
        }
        if (version instanceof Number number) {
            return number.longValue();
        }
        if (version instanceof String text) {
            return Long.parseLong(text);
        }
        throw new IllegalStateException("Version de session du taxpayer indisponible : " + taxpayerId);
    }
}
