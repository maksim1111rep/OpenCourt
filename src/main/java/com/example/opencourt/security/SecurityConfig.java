package com.example.opencourt.security;

import com.example.opencourt.auth.service.DatabaseJwtAuthoritiesConverter;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableResilientMethods
public class SecurityConfig {

    private final DatabaseJwtAuthoritiesConverter databaseJwtAuthoritiesConverter;

    public SecurityConfig(DatabaseJwtAuthoritiesConverter databaseJwtAuthoritiesConverter) {
        this.databaseJwtAuthoritiesConverter = databaseJwtAuthoritiesConverter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/admin/users/{userId}").hasRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/admin/users/{userId}/add-role")
                        .hasRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/admin/users/{userId}/roles/{role}")
                        .hasRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/sports-centers/{id}").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/sports-centers/{id}").permitAll()
                        .requestMatchers(HttpMethod.GET, "/sports-centers/{id}/admins")
                        .hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR")
                        .requestMatchers(HttpMethod.POST, "/sports-centers").hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR")
                        .requestMatchers(HttpMethod.POST, "/sports-centers/{centerId}/assign-admin")
                        .hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR")
                        .requestMatchers(HttpMethod.PATCH, "/sports-centers/{id}")
                        .hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR", "CENTER_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/sports-centers/{id}")
                        .hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR")
                        .requestMatchers(HttpMethod.GET, "/admin/sports-centers/pending").hasAnyRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/admin/sports-centers/{id}").hasRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/admin/sports-centers/{id}/approve").hasRole("HEAD_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/sports-centers/{sportsCenterId}/admins/{targetUserId}")
                        .hasAnyRole("HEAD_ADMIN", "CENTER_CREATOR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider daoAuthenticationProvider = new DaoAuthenticationProvider(userDetailsService);
        daoAuthenticationProvider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(daoAuthenticationProvider);
    }

    @Bean
    public SecretKey jwtSecret(@Value("${app.jwt.secret}") String secret) {
        byte[] bytes = Base64.getDecoder().decode(secret);
        if (bytes.length < 32) {
            throw new IllegalArgumentException("JWT key must be at least 32 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey secretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey secretKey, @Value("${app.jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator();
        timestampValidator.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
                List.of(timestampValidator, new JwtIssuerValidator(issuer))));
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(databaseJwtAuthoritiesConverter);
        return converter;
    }
}
