package lk.aasana.auth.service;

import lk.aasana.auth.dto.AuthDtos.Login;
import lk.aasana.auth.dto.AuthDtos.Register;
import lk.aasana.auth.dto.AuthDtos.Tokens;
import lk.aasana.auth.dto.AuthDtos.UserView;
import lk.aasana.auth.entity.AuthProvider;
import lk.aasana.auth.entity.RefreshToken;
import lk.aasana.auth.entity.UserAccount;
import lk.aasana.auth.repository.RefreshTokenRepository;
import lk.aasana.auth.repository.UserRepository;
import lk.aasana.auth.security.AccessTokens;
import lk.aasana.auth.security.GoogleIdentityVerifier.Identity;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private static final Duration REFRESH_LIFETIME = Duration.ofDays(30);
    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final AccessTokens accessTokens;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, AccessTokens accessTokens,
                       PasswordEncoder passwords, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.passwords = passwords;
        this.clock = clock;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public Tokens register(Register request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Password must be at most 72 UTF-8 bytes.");
        }
        Instant now = clock.instant();
        UUID id = UUID.randomUUID();
        if (users.insert(id, email(request.email()), passwords.encode(request.password()), request.fullName().strip(),
                null, AuthProvider.LOCAL.name(), null, now) == 0) {
            throw new ConflictException("An account already exists for this email.");
        }
        return issue(users.findById(id).orElseThrow(), now);
    }

    @Transactional
    public Tokens login(Login request) {
        UserAccount account = users.findByEmail(email(request.email())).orElse(null);
        String hash = account == null || account.getPasswordHash() == null ? dummyHash : account.getPasswordHash();
        boolean matches = passwordMatches(request.password(), hash);
        if (!matches || account == null || account.getPasswordHash() == null || !account.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        return issue(account, clock.instant());
    }

    @Transactional
    public Tokens google(Identity identity, String existingPassword) {
        Instant now = clock.instant();
        var linked = users.findByProviderIdForUpdate(identity.subject());
        if (linked.isPresent()) {
            UserAccount account = linked.get();
            requireEnabled(account);
            account.linkGoogle(identity.subject(), identity.avatarUrl(), now);
            return issue(account, now);
        }

        UUID id = UUID.randomUUID();
        if (users.insert(id, identity.email(), null, identity.fullName(), identity.avatarUrl(),
                AuthProvider.GOOGLE.name(), identity.subject(), now) == 1) {
            return issue(users.findById(id).orElseThrow(), now);
        }

        UserAccount account = users.findByProviderIdForUpdate(identity.subject()).orElseGet(() ->
                users.findByEmailForUpdate(identity.email()).orElseThrow(() ->
                        new ConflictException("The Google identity could not be linked. Retry sign-in.")));
        requireEnabled(account);
        if (!identity.subject().equals(account.getProviderId())) {
            if (account.getProviderId() != null) {
                throw new ConflictException("The account is linked to another Google identity.");
            }
            if (account.getPasswordHash() == null || !passwordMatches(existingPassword, account.getPasswordHash())) {
                throw new ConflictException("The existing account password is required to link Google sign-in.");
            }
        }
        account.linkGoogle(identity.subject(), identity.avatarUrl(), now);
        try {
            users.flush();
        } catch (DataIntegrityViolationException race) {
            throw new ConflictException("The Google identity is already linked to an account.");
        }
        return issue(account, now);
    }

    @Transactional
    public Tokens refresh(String rawToken) {
        RefreshToken previous = refreshTokens.findForUpdate(hash(rawToken)).orElseThrow(AuthService::invalidRefresh);
        Instant now = clock.instant();
        if (!previous.isActiveAt(now) || !previous.getUser().isEnabled()) {
            throw invalidRefresh();
        }
        previous.revoke();
        return issue(previous.getUser(), now);
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findForUpdate(hash(rawToken)).ifPresent(RefreshToken::revoke);
    }

    private Tokens issue(UserAccount account, Instant now) {
        byte[] entropy = new byte[32];
        random.nextBytes(entropy);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        refreshTokens.save(new RefreshToken(account, hash(rawToken), now.plus(REFRESH_LIFETIME), now));
        return new Tokens(accessTokens.issue(account), rawToken, UserView.of(account));
    }

    private boolean passwordMatches(String password, String stored) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72
                && passwords.matches(password, stored);
    }

    private static void requireEnabled(UserAccount account) {
        if (!account.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account is unavailable.");
        }
    }

    private static ResponseStatusException invalidRefresh() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired.");
    }

    private static String email(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
