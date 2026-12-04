package com.bilimini.service;

import com.bilimini.dto.LoginRequest;
import com.bilimini.dto.RegisterRequest;
import com.bilimini.entity.User;
import com.bilimini.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String DEFAULT_JWT_SECRET = "bili-mini-development-secret-key-change-before-production";

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;
    private final MeterRegistry meterRegistry;
    private final SecretKey jwtKey;
    private final long expirationHours;

    public AuthService(
            UserRepository userRepository,
            BCryptPasswordEncoder passwordEncoder,
            LoginRateLimiter loginRateLimiter,
            MeterRegistry meterRegistry,
            @Value("${app.jwt-secret}") String jwtSecret,
            @Value("${app.jwt-expiration-hours}") long expirationHours) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
        this.meterRegistry = meterRegistry;
        String secret = jwtSecret == null ? "" : jwtSecret.trim();
        if (secret.isEmpty() || DEFAULT_JWT_SECRET.equals(secret) || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            byte[] generated = new byte[32];
            new SecureRandom().nextBytes(generated);
            this.jwtKey = Keys.hmacShaKeyFor(generated);
            log.warn("未配置安全的 JWT_SECRET，本次启动已生成随机密钥；重启后登录状态会失效，生产环境请显式配置");
        } else {
            this.jwtKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        }
        this.expirationHours = expirationHours;
    }

    @Transactional
    public Map<String, Object> register(RegisterRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("用户名已存在");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname().trim());
        user = userRepository.save(user);
        log.info("新用户注册成功: id={}, username={}", user.getId(), user.getUsername());
        return loginResult(user);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> login(LoginRequest request, String clientIp) {
        String username = request.username().trim();
        String rateKey = (clientIp == null ? "unknown" : clientIp) + "|" + username.toLowerCase();
        loginRateLimiter.check(rateKey);
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPassword())) {
            loginRateLimiter.failure(rateKey);
            meterRegistry.counter("auth.login.failed").increment();
            if (user != null) {
                log.warn("登录失败，密码错误: username={}", user.getUsername());
            }
            throw new IllegalArgumentException("用户名或密码错误");
        }
        if (user.getStatus() != 1) {
            loginRateLimiter.failure(rateKey);
            meterRegistry.counter("auth.login.failed").increment();
            throw new IllegalArgumentException("账号已被禁用");
        }
        loginRateLimiter.success(rateKey);
        meterRegistry.counter("auth.login.success").increment();
        log.info("用户登录成功: id={}, username={}", user.getId(), user.getUsername());
        return loginResult(user);
    }

    public Optional<User> optionalUser(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return Optional.empty();
        }
        try {
            String token = authorization.substring(7);
            Claims claims = Jwts.parser().verifyWith(jwtKey).build()
                    .parseSignedClaims(token).getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            Integer tokenVersion = claims.get("ver", Integer.class);
            return userRepository.findById(userId)
                    .filter(user -> user.getStatus() == 1)
                    .filter(user -> tokenVersion != null && tokenVersion.equals(user.getTokenVersion()));
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public Map<String, Object> userView(User user) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("username", user.getUsername());
        result.put("nickname", user.getNickname());
        result.put("avatar", user.getAvatar());
        result.put("introduction", user.getIntroduction());
        result.put("role", user.getRole());
        result.put("createTime", user.getCreateTime());
        return result;
    }

    private Map<String, Object> loginResult(User user) {
        Instant now = Instant.now();
        String token = Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("role", user.getRole())
                .claim("ver", user.getTokenVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofHours(expirationHours))))
                .signWith(jwtKey)
                .compact();
        return Map.of("token", token, "user", userView(user));
    }
}
