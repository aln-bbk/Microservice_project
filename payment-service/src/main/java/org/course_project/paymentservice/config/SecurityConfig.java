package org.course_project.paymentservice.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  public JwtDecoder jwtDecoder(
   @Value("${app.jwt.jwk-set-uri}") String jwkSetUri,
   @Value("${app.jwt.issuer}") String issuer) {

    NimbusJwtDecoder decoder=NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();

    OAuth2TokenValidator<Jwt> claims = jwt->{
      String role = jwt.getClaimAsString("role");
      Object userId =jwt.getClaim("userId");

      boolean validUserId = userId instanceof Number number && number.longValue() > 0
          && jwt.getSubject() != null && jwt.getSubject().equals(number.toString());

      boolean valid = ("USER".equals(role)||"ADMIN".equals(role)) && validUserId
          && "access".equals(jwt.getClaimAsString("tokenType"))
          && jwt.getClaimAsString("email") != null;

      return valid?OAuth2TokenValidatorResult.success():
          OAuth2TokenValidatorResult.failure(
              new OAuth2Error("invalid_token"));
    };

    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(JwtValidators
            .createDefaultWithIssuer(issuer),claims));
    return decoder;
  }

  @Bean
  public JwtAuthenticationConverter jwtAuthenticationConverter() {

    JwtAuthenticationConverter c = new JwtAuthenticationConverter();

    c.setJwtGrantedAuthoritiesConverter(jwt->List.of(
        new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))));

    return c;
  }

  @Bean
  public SecurityFilterChain filter(
      HttpSecurity http,
      JwtAuthenticationConverter converter) {

    return http
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            s->s.sessionCreationPolicy(
                SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            a->a.requestMatchers(
                "/actuator/health",
                "/actuator/health/**")
                .permitAll()
                .anyRequest()
                .authenticated())
        .oauth2ResourceServer(
            o->o.jwt(
                j->j.jwtAuthenticationConverter(converter)))
        .build();
  }
}