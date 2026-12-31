package com.civicfix.identity.domain;

import com.civicfix.common.Hashes;
import com.civicfix.common.errors.ConflictException;
import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.UnauthorizedException;
import com.civicfix.common.security.AuthProperties;
import com.civicfix.common.security.CurrentUser;
import com.civicfix.identity.data.AppUserRepository;
import com.civicfix.identity.data.RefreshTokenRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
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
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AuthService {

    private static final String EMAIL_TAKEN = "An account with this email already exists.";
    private static final String BAD_CREDENTIALS = "Email or password is incorrect.";
    private static final String SESSION_ENDED = "Your session has ended. Sign in again.";

    /** How long a swapped refresh token still works, in case the answer with the new one got lost. */
    private static final Duration SECOND_CHANCE = Duration.ofSeconds(30);

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final LoginAttemptLimiter limiter;
    private final AuthProperties properties;
    private final TransactionTemplate transaction;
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
            TransactionTemplate transaction,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.limiter = limiter;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("no-such-user");
    }

    /** Not one transaction, because a refused registration must still be counted. */
    public AppUser register(String email, String password, String fullName, String ip) {
        limiter.beginRegistration(ip);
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

    /** Checking a password is slow on purpose, so no database connection is held meanwhile. */
    public Session login(String email, String password, String ip) {
        String normalized = normalize(email);
        limiter.begin(normalized, ip);

        Optional<AppUser> found = users.findByEmail(normalized);
        // Hash even for an unknown email, so response time does not reveal which emails exist.
        boolean matches = passwordEncoder.matches(password, found.map(AppUser::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !matches || !found.get().isEnabled()) {
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }

        limiter.succeeded(normalized, ip);
        return transaction.execute(tx -> {
            // Read again: the account may have been disabled while the password was checked.
            AppUser user = users.findById(found.get().getId()).filter(AppUser::isEnabled)
                    .orElseThrow(() -> new UnauthorizedException(BAD_CREDENTIALS));
            refreshTokens.deleteExpiredForUser(user.getId(), clock.instant());
            return startSession(user);
        });
    }

    /**
     * Ends every session of the user and starts a new one for the caller. The current password is
     * needed, so that a phone left unlocked is not enough, and wrong ones count like failed logins.
     */
    public Session changePassword(long userId, String current, String replacement, String ip) {
        AppUser found = users.findById(userId).orElseThrow();
        limiter.begin(found.getEmail(), ip);
        if (!passwordEncoder.matches(current, found.getPasswordHash())) {
            throw new InvalidFieldException("currentPassword", "This is not your current password.");
        }
        limiter.succeeded(found.getEmail(), ip);
        String hash = passwordEncoder.encode(replacement);
        return transaction.execute(tx -> {
            AppUser user = users.findForUpdate(userId).orElseThrow();
            if (!user.isEnabled() || !user.getPasswordHash().equals(found.getPasswordHash())) {
                throw new ConflictException("Your account was changed at the same time. Try again.");
            }
            user.changePassword(hash);
            Session session = startSession(user);
            users.flush();
            // Deleted, not revoked: another browser that still sends its old token must not look like a
            // thief, which would end this new session too.
            refreshTokens.deleteOthers(userId, Hashes.sha256(session.refreshToken()));
            return session;
        });
    }

    /**
     * Swaps a refresh token for a new one. Presenting a token that was already swapped means two
     * parties hold it, so every session of that user is revoked.
     *
     * <p>Unless the swap was only seconds ago. Then it is far more likely that the page was reloaded or
     * the connection broke before the new token arrived, so the caller gets another one.
     *
     * <p>{@code noRollbackFor} matters: without it, the exception would undo that revocation.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public Session refresh(String rawToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens.findForUpdate(Hashes.sha256(rawToken))
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));
        boolean answerLost = token.wasReplacedAfter(now.minus(SECOND_CHANCE));
        if (token.isRevoked() && !answerLost) {
            refreshTokens.revokeAllForUser(token.getUserId(), now);
            throw new UnauthorizedException(SESSION_ENDED);
        }
        if (token.isExpired(now)) {
            throw new UnauthorizedException(SESSION_ENDED);
        }
        if (!answerLost) {
            token.replace(now);
        }
        AppUser user = users.findById(token.getUserId())
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new UnauthorizedException(SESSION_ENDED));
        return startSession(user);
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findForUpdate(Hashes.sha256(rawToken)).ifPresent(token -> {
            token.revoke(clock.instant());
            refreshTokens.endSecondChances(token.getUserId());
        });
    }

    private Session startSession(AppUser user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(
                // A fast hash is enough: the token is 256 random bits, so it cannot be guessed like a password.
                user.getId(), Hashes.sha256(rawToken), clock.instant().plus(properties.refreshTokenTtl())));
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
                .claim(CurrentUser.SESSION_VERSION, user.getSessionVersion())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
