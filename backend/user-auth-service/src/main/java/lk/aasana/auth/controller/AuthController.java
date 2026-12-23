package lk.aasana.auth.controller;

import jakarta.validation.Valid;
import lk.aasana.auth.dto.AuthDtos.GoogleLogin;
import lk.aasana.auth.dto.AuthDtos.Login;
import lk.aasana.auth.dto.AuthDtos.Refresh;
import lk.aasana.auth.dto.AuthDtos.Register;
import lk.aasana.auth.dto.AuthDtos.Tokens;
import lk.aasana.auth.security.AccessTokens;
import lk.aasana.auth.security.GoogleIdentityVerifier;
import lk.aasana.auth.service.AuthService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

@RestController
public class AuthController {
    private final AuthService auth;
    private final GoogleIdentityVerifier google;
    private final AccessTokens accessTokens;

    public AuthController(AuthService auth, GoogleIdentityVerifier google, AccessTokens accessTokens) {
        this.auth = auth;
        this.google = google;
        this.accessTokens = accessTokens;
    }

    @PostMapping("/api/auth/register")
    public ResponseEntity<Tokens> register(@Valid @RequestBody Register request) {
        return tokenResponse(HttpStatus.CREATED, auth.register(request));
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<Tokens> login(@Valid @RequestBody Login request) {
        return tokenResponse(HttpStatus.OK, auth.login(request));
    }

    @PostMapping("/api/auth/google")
    public ResponseEntity<Tokens> google(@Valid @RequestBody GoogleLogin request) {
        return tokenResponse(HttpStatus.OK, auth.google(google.verify(request.idToken()), request.existingPassword()));
    }

    @PostMapping("/api/auth/refresh")
    public ResponseEntity<Tokens> refresh(@Valid @RequestBody Refresh request) {
        return tokenResponse(HttpStatus.OK, auth.refresh(request.refreshToken()));
    }

    @PostMapping("/api/auth/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody Refresh request) {
        auth.logout(request.refreshToken());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(accessTokens.jwks());
    }

    @GetMapping("/.well-known/openid-configuration")
    public Map<String, Object> discovery() {
        return accessTokens.discovery();
    }

    private static ResponseEntity<Tokens> tokenResponse(HttpStatus status, Tokens tokens) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(tokens);
    }
}
