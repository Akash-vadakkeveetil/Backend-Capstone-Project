package com.bookworm.service;

import com.bookworm.config.AppProperties;
import com.bookworm.domain.User;
import com.bookworm.dto.Dtos.LoginRequest;
import com.bookworm.dto.Dtos.RegisterRequest;
import com.bookworm.dto.Dtos.TokenResponse;
import com.bookworm.dto.Dtos.UserProfile;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final AppProperties props;
    private final Clock clock;

    /** Hash of a random value, used to keep login timing constant when the email is unknown. */
    private String dummyHash;

    @jakarta.annotation.PostConstruct
    void init() {
        dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public UserProfile register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setFirstName(req.firstName().trim());
        u.setLastName(req.lastName().trim());
        u.setPhone(req.phone());
        u.setRole(User.Role.CUSTOMER);
        u = users.save(u);
        log.info("User registered userId={}", u.getId());
        return profile(u);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        User u = users.findByEmail(email).orElse(null);
        boolean ok = encoder.matches(req.password(), u == null ? dummyHash : u.getPasswordHash());
        if (u == null || !ok) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        Duration ttl = Duration.ofMinutes(props.security().jwtTtlMinutes());
        Instant now = Instant.now(clock);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(u.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim("role", u.getRole().name())
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", ttl.toSeconds());
    }

    @Transactional(readOnly = true)
    public UserProfile me(Long userId) {
        return profile(users.findById(userId).orElseThrow(() -> ApiException.unauthorized("Unknown user")));
    }

    private UserProfile profile(User u) {
        return new UserProfile(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(), u.getPhone(),
                u.getRole().name(), u.getGiftPoints());
    }
}
