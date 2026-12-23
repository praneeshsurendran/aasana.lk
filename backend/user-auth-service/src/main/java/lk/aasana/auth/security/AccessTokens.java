package lk.aasana.auth.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lk.aasana.auth.entity.UserAccount;
import lk.aasana.common.security.AasanaSecurity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class AccessTokens {
    private static final Duration LIFETIME = Duration.ofMinutes(15);

    private final RSAKey key;
    private final RSASSASigner signer;
    private final RSAPublicKey publicKey;
    private final Clock clock;
    private final String issuer;
    private final String audience;
    private final String publicJwksUri;

    public AccessTokens(Clock clock, Environment environment,
                        @Value("${aasana.auth.issuer}") String issuer,
                        @Value("${aasana.auth.audience}") String audience,
                        @Value("${aasana.auth.public-jwks-uri}") String publicJwksUri,
                        @Value("${aasana.auth.private-key}") String privatePem,
                        @Value("${aasana.auth.public-key}") String publicPem) {
        boolean development = environment.matchesProfiles("dev & !aws");
        this.clock = clock;
        this.issuer = httpUri(issuer, development);
        if (!StringUtils.hasText(audience)) {
            throw new IllegalArgumentException("JWT_AUDIENCE is required.");
        }
        this.audience = audience;
        this.publicJwksUri = httpUri(publicJwksUri, development);
        try {
            RSAPrivateCrtKey privateKey;
            if (development && !StringUtils.hasText(privatePem) && !StringUtils.hasText(publicPem)) {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                var pair = generator.generateKeyPair();
                this.publicKey = (RSAPublicKey) pair.getPublic();
                privateKey = (RSAPrivateCrtKey) pair.getPrivate();
            } else {
                if (!StringUtils.hasText(privatePem) || !StringUtils.hasText(publicPem)) {
                    throw new IllegalArgumentException("JWT_PRIVATE_KEY and JWT_PUBLIC_KEY must be set together.");
                }
                KeyFactory factory = KeyFactory.getInstance("RSA");
                privateKey = (RSAPrivateCrtKey) factory.generatePrivate(new PKCS8EncodedKeySpec(pem(privatePem, "PRIVATE KEY")));
                this.publicKey = (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(pem(publicPem, "PUBLIC KEY")));
            }
            if (publicKey.getModulus().bitLength() < 2048 || !publicKey.getModulus().equals(privateKey.getModulus())
                    || !publicKey.getPublicExponent().equals(privateKey.getPublicExponent())) {
                throw new IllegalArgumentException("JWT keys must be a matching RSA pair of at least 2048 bits.");
            }
            RSAKey publicJwk = new RSAKey.Builder(publicKey).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).build();
            this.key = new RSAKey.Builder(publicKey).privateKey(privateKey).keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256).keyID(publicJwk.computeThumbprint().toString()).build();
            this.signer = new RSASSASigner(key);
        } catch (GeneralSecurityException | JOSEException | ClassCastException failure) {
            throw new IllegalArgumentException("JWT keys must be PKCS#8 private and X.509 public RSA PEM keys.", failure);
        }
    }

    public String issue(UserAccount account) {
        Instant now = clock.instant();
        var claims = new JWTClaimsSet.Builder().issuer(issuer).audience(audience)
                .subject(account.getId().toString()).jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now)).notBeforeTime(Date.from(now)).expirationTime(Date.from(now.plus(LIFETIME)))
                .claim("token_use", "access").claim("email", account.getEmail()).claim("name", account.getFullName())
                .claim("roles", List.of(account.getRole())).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT)
                .keyID(key.getKeyID()).build(), claims);
        try {
            jwt.sign(signer);
            return jwt.serialize();
        } catch (JOSEException failure) {
            throw new IllegalStateException("Could not issue access token.", failure);
        }
    }

    public Map<String, Object> jwks() {
        return new JWKSet(key.toPublicJWK()).toJSONObject();
    }

    public Map<String, Object> discovery() {
        return Map.of("issuer", issuer, "jwks_uri", publicJwksUri,
                "id_token_signing_alg_values_supported", List.of("RS256"));
    }

    public JwtDecoder decoder() {
        var decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();
        decoder.setJwtValidator(AasanaSecurity.accessTokenValidator(issuer, audience));
        return decoder;
    }

    private static byte[] pem(String value, String label) {
        String normalized = value.replace("\\n", "\n").strip();
        String begin = "-----BEGIN " + label + "-----";
        String end = "-----END " + label + "-----";
        if (!normalized.startsWith(begin) || !normalized.endsWith(end)) {
            throw new IllegalArgumentException("Invalid PEM format for " + label + ".");
        }
        String content = normalized.substring(begin.length(), normalized.length() - end.length());
        return Base64.getDecoder().decode(content.replaceAll("\\s", ""));
    }

    private static String httpUri(String value, boolean development) {
        URI uri = URI.create(value);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !("https".equals(uri.getScheme()) || development && "http".equals(uri.getScheme()))) {
            throw new IllegalArgumentException("JWT issuer and public JWKS URI must be valid HTTPS URLs outside dev.");
        }
        return value;
    }
}
