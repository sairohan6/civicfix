package com.civicfix.identity.domain;

import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.UnauthorizedException;
import com.civicfix.common.security.AuthProperties;
import com.civicfix.identity.data.AppUserRepository;
import com.civicfix.identity.data.RefreshTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String EMAIL_TAKEN = "An account with this email already exists.";
    private static final String BAD_CREDENTIALS = "Email or password is incorrect.";
    private static final String SESSION_ENDED = "Your session has ended. Sign in again.";

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final LoginAttemptLimiter limiter;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    AuthService(
            AppUserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            LoginAttemptLimiter limiter,
            AuthProperties properties,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.limiter = limiter;
        this.properties = properties;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("no-such-user");
    }

    @Transactional
    public AppUser register(String email, String password, String fullName) {
        String normalized = normalize(email);
        if (users.findByEmail(normalized).isPresent()) {
            throw new ConflictException(EMAIL_TAKEN);
        }
        AppUser user = AppUser.citizen(
                normalized, passwordEncoder.encode(password), fullName.strip(), clock.instant());
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two registrations can both pass the check above; the unique index decides.
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("ux_user_email")) {
                throw new ConflictException(EMAIL_TAKEN);
            }
            throw e;
        }
    }

    @Transactional
    public Session login(String email, String password, String ip) {
        String normalized = normalize(email);
        limiter.check(normalized, ip);

        Optional<AppUser> found = users.findByEmail(normalized);
        // Hash even for an unknown email, so response time does not reveal which emails exist.
        boolean matches = passwordEncoder.matches(password, found.map(AppUser::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !matches || !found.get().isEnabled()) {
            limiter.recordFailure(normalized, ip);
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }

        limiter.recordSuccess(normalized, ip);
        AppUser user = found.get();
        refreshTokens.deleteExpiredForUser(user.getId(), clock.instant());
        return startSession(user);
    }

    /**
     * Swaps a refresh token for a new one. Presenting a token that was already swapped means two
     * parties hold it, so every session of that user is revoked.
     *
     * <p>{@code noRollbackFor} matters: without it, the exception would undo that revocation.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session refresh(String rawToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens.findForUpdate(hash(rawToken))
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));
        if (token.isRevoked()) {
            refreshTokens.revokeAllForUser(token.getUserId(), now);
            throw new UnauthorizedException(SESSION_ENDED);
        }
        if (token.isExpired(now)) {
            throw new UnauthorizedException(SESSION_ENDED);
        }
        token.revoke(now);
        AppUser user = users.findById(token.getUserId())
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));
        return startSession(user);
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findForUpdate(hash(rawToken)).ifPresent(token -> token.revoke(clock.instant()));
    }

    private Session startSession(AppUser user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(
                user.getId(), hash(rawToken), clock.instant().plus(properties.refreshTokenTtl())));
        return new Session(user, accessToken(user), properties.accessTokenTtl(), rawToken);
    }

    private String accessToken(AppUser user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim("role", user.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /** A fast hash is enough here: the token is 256 random bits, so it cannot be guessed like a password. */
    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
