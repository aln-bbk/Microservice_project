package org.course_project.authenticationService.service;

import org.course_project.authenticationService.dto.CreateCredentialsRequest;
import org.course_project.authenticationService.dto.LoginRequest;
import org.course_project.authenticationService.dto.TokenResponse;
import org.course_project.authenticationService.entity.Credential;
import org.course_project.authenticationService.entity.RefreshToken;
import org.course_project.authenticationService.entity.Role;
import org.course_project.authenticationService.repository.CredentialRepository;
import org.course_project.authenticationService.repository.RefreshTokenRepository;
import org.course_project.authenticationService.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

  @Mock
  private CredentialRepository credentialRepository;

  @Mock
  private PasswordEncoder passwordEncoder;

  @Mock
  private RefreshTokenRepository refreshTokenRepository;

  @Mock
  private JwtService jwtService;

  @InjectMocks
  private AuthenticationService service;

  private Credential credential;

  @BeforeEach
  void setUp() {
    credential = new Credential(42L, "alice", "encoded-password", Role.USER);
  }

  @Test
  void loginVerifiesPasswordAndPersistsHashedRefreshToken() {
    when(credentialRepository.findByLogin("alice"))
        .thenReturn(Optional.of(credential));
    when(passwordEncoder.matches("correct-password", "encoded-password"))
        .thenReturn(true);
    when(jwtService.generateAccessToken(credential)).thenReturn("access-token");
    when(jwtService.generateRefreshToken(credential)).thenReturn("refresh-token");
    when(jwtService.decodeAndValidate("refresh-token", "refresh"))
        .thenReturn(jwt(42L, "refresh", "refresh-token"));
    when(jwtService.hashToken("refresh-token")).thenReturn("refresh-token-hash");

    TokenResponse result = service.login(
        new LoginRequest("alice", "correct-password")
    );

    assertEquals(new TokenResponse(
        "access-token",
        "refresh-token",
        "Bearer"
    ), result);
    ArgumentCaptor<RefreshToken> storedToken =
        ArgumentCaptor.forClass(RefreshToken.class);
    verify(refreshTokenRepository).save(storedToken.capture());
    assertEquals(42L, storedToken.getValue().getUserId());
    assertEquals("refresh-token-hash", storedToken.getValue().getTokenHash());
    assertEquals(
        Instant.parse("2030-01-01T00:00:00Z"),
        storedToken.getValue().getExpiresAt().toInstant()
    );
    assertFalse(storedToken.getValue().isRevoked());
  }

  @Test
  void loginRejectsUnknownLoginWithoutCheckingPassword() {
    when(credentialRepository.findByLogin("missing"))
        .thenReturn(Optional.empty());

    assertThrows(
        BadCredentialsException.class,
        () -> service.login(new LoginRequest("missing", "password"))
    );

    verifyNoInteractions(passwordEncoder, jwtService, refreshTokenRepository);
  }

  @Test
  void loginRejectsWrongPasswordWithoutIssuingTokens() {
    when(credentialRepository.findByLogin("alice"))
        .thenReturn(Optional.of(credential));
    when(passwordEncoder.matches("wrong-password", "encoded-password"))
        .thenReturn(false);

    assertThrows(
        BadCredentialsException.class,
        () -> service.login(new LoginRequest("alice", "wrong-password"))
    );

    verifyNoInteractions(jwtService, refreshTokenRepository);
  }

  @Test
  void refreshRevokesOldTokenAndIssuesReplacement() {
    RefreshToken oldToken = new RefreshToken(
        42L,
        "old-hash",
        OffsetDateTime.now().plusDays(1)
    );
    when(jwtService.decodeAndValidate("old-token", "refresh"))
        .thenReturn(jwt(42L, "refresh", "old-token"));
    when(jwtService.hashToken("old-token")).thenReturn("old-hash");
    when(refreshTokenRepository.findByTokenHashForUpdate("old-hash"))
        .thenReturn(Optional.of(oldToken));
    when(credentialRepository.findByUserId(42L))
        .thenReturn(Optional.of(credential));
    when(jwtService.generateAccessToken(credential)).thenReturn("new-access");
    when(jwtService.generateRefreshToken(credential)).thenReturn("new-refresh");
    when(jwtService.decodeAndValidate("new-refresh", "refresh"))
        .thenReturn(jwt(42L, "refresh", "new-refresh"));
    when(jwtService.hashToken("new-refresh")).thenReturn("new-hash");

    TokenResponse result = service.refresh("old-token");

    assertEquals(new TokenResponse("new-access", "new-refresh", "Bearer"), result);
    assertTrue(oldToken.isRevoked());
    verify(refreshTokenRepository).save(oldToken);
    verify(refreshTokenRepository).save(
        org.mockito.ArgumentMatchers.argThat(token ->
            token.getUserId().equals(42L)
                && token.getTokenHash().equals("new-hash")
                && !token.isRevoked()
        )
    );
  }

  @Test
  void refreshRejectsInvalidJwt() {
    when(jwtService.decodeAndValidate("bad-token", "refresh"))
        .thenThrow(new JwtException("invalid"));

    assertThrows(
        BadCredentialsException.class,
        () -> service.refresh("bad-token")
    );

    verifyNoInteractions(refreshTokenRepository, credentialRepository);
  }

  @Test
  void refreshRejectsRevokedTokenWithoutIssuingReplacement() {
    RefreshToken revoked = new RefreshToken(
        42L,
        "revoked-hash",
        OffsetDateTime.now().plusDays(1)
    );
    revoked.revoke();
    when(jwtService.decodeAndValidate("old-token", "refresh"))
        .thenReturn(jwt(42L, "refresh", "old-token"));
    when(jwtService.hashToken("old-token")).thenReturn("revoked-hash");
    when(refreshTokenRepository.findByTokenHashForUpdate("revoked-hash"))
        .thenReturn(Optional.of(revoked));

    assertThrows(
        BadCredentialsException.class,
        () -> service.refresh("old-token")
    );

    verify(credentialRepository, never()).findByUserId(42L);
    verify(refreshTokenRepository, never()).save(revoked);
  }

  @Test
  void validateTokenReturnsClaimsOnlyForAccessTokens() {
    when(jwtService.decodeAndValidate("access-token", "access"))
        .thenReturn(jwt(42L, "access", "access-token"));
    when(jwtService.decodeAndValidate("refresh-token", "access"))
        .thenThrow(new JwtException("wrong type"));

    assertEquals(Map.of(
        "valid", true,
        "tokenType", "access",
        "userId", "42",
        "role", "USER"
    ), service.validateToken("access-token"));
    assertEquals(
        Map.of("valid", false),
        service.validateToken("refresh-token")
    );
  }

  @Test
  void createCredentialsHashesPasswordAndAssignsUserRole() {
    CreateCredentialsRequest request =
        new CreateCredentialsRequest(42L, "alice", "long-enough-password");
    when(credentialRepository.existsByLogin("alice")).thenReturn(false);
    when(credentialRepository.existsByUserId(42L)).thenReturn(false);
    when(passwordEncoder.encode("long-enough-password"))
        .thenReturn("encoded-password");

    service.createCredentials(request);

    verify(credentialRepository).save(
        org.mockito.ArgumentMatchers.argThat(saved ->
            saved.getUserId().equals(42L)
                && saved.getLogin().equals("alice")
                && saved.getPasswordHash().equals("encoded-password")
                && saved.getRole() == Role.USER
        )
    );
  }

  @Test
  void createCredentialsRejectsDuplicateLoginAndUserId() {
    when(credentialRepository.existsByLogin("alice")).thenReturn(true);
    ResponseStatusException duplicateLogin = assertThrows(
        ResponseStatusException.class,
        () -> service.createCredentials(
            new CreateCredentialsRequest(42L, "alice", "long-enough-password")
        )
    );
    assertEquals(HttpStatus.CONFLICT, duplicateLogin.getStatusCode());
    verify(credentialRepository, never()).save(org.mockito.ArgumentMatchers.any());

    when(credentialRepository.existsByLogin("bob")).thenReturn(false);
    when(credentialRepository.existsByUserId(42L)).thenReturn(true);
    ResponseStatusException duplicateUser = assertThrows(
        ResponseStatusException.class,
        () -> service.createCredentials(
            new CreateCredentialsRequest(42L, "bob", "long-enough-password")
        )
    );
    assertEquals(HttpStatus.CONFLICT, duplicateUser.getStatusCode());
    verify(credentialRepository, never()).save(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void createCredentialsRejectsPasswordsLongerThanBcryptByteLimit() {
    when(credentialRepository.existsByLogin("alice")).thenReturn(false);
    when(credentialRepository.existsByUserId(42L)).thenReturn(false);

    ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> service.createCredentials(
            new CreateCredentialsRequest(42L, "alice", "a".repeat(73))
        )
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    verifyNoInteractions(passwordEncoder);
    verify(credentialRepository, never()).save(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void deleteCredentialsRemovesRefreshTokensAndCredential() {
    service.deleteCredentials(42L);

    verify(refreshTokenRepository).deleteAllByUserId(42L);
    verify(credentialRepository).deleteByUserId(42L);
  }

  private Jwt jwt(long userId, String tokenType, String tokenValue) {
    Instant issuedAt = Instant.parse("2029-01-01T00:00:00Z");
    return Jwt.withTokenValue(tokenValue)
        .header("alg", "RS256")
        .issuer("authentication-service")
        .subject(Long.toString(userId))
        .issuedAt(issuedAt)
        .expiresAt(Instant.parse("2030-01-01T00:00:00Z"))
        .claim("userId", userId)
        .claim("role", "USER")
        .claim("tokenType", tokenType)
        .build();
  }
}
