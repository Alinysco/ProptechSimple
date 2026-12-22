package ma.ensaj.proptech.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import ma.ensaj.proptech.security.CustomOidcUserService;
import ma.ensaj.proptech.security.CustomUserDetailsService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public AuthenticationManager authenticationManager(
            CustomUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    // Chaîne 1 : API REST stateless sécurisée par JWT
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
        http
            .securityMatcher("/api/**")
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/integrations/paiements/callback").permitAll()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)));
        return http.build();
    }

    // Chaîne 2 : Pages Web MVC sécurisées par session + CSRF + OIDC Google
    @Bean
    @Order(2)
    public SecurityFilterChain mvcSecurityFilterChain(
            HttpSecurity http,
            CustomUserDetailsService userDetailsService,
            CustomOidcUserService customOidcUserService) throws Exception {
        AuthenticationSuccessHandler apresConnexion = destinationApresConnexion();
        http
            .userDetailsService(userDetailsService)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/").permitAll()
                .requestMatchers("/css/**", "/js/**", "/images/**", "/oauth2/**", "/login/**", "/register", "/error", "/access-denied").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("email")
                .successHandler(apresConnexion)
                .failureUrl("/login?error")
                .permitAll()
            )
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .exceptionHandling(errors -> errors.accessDeniedPage("/access-denied"))
            .oauth2Login(oauth2 -> oauth2
                .loginPage("/login")
                .successHandler(apresConnexion)
                .userInfoEndpoint(userInfo -> userInfo.oidcUserService(customOidcUserService))
                .failureHandler((request, response, exception) -> response.sendRedirect("/login?error"))
            );
        return http.build();
    }

    private AuthenticationSuccessHandler destinationApresConnexion() {
        return (request, response, authentication) -> {
            boolean estCandidat = false;
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                if ("ROLE_CANDIDAT".equals(authority.getAuthority())) {
                    estCandidat = true;
                    break;
                }
            }
            if (estCandidat) {
                response.sendRedirect(request.getContextPath() + "/annonces/catalogue");
            } else {
                response.sendRedirect(request.getContextPath() + "/dashboard");
            }
        };
    }
}
