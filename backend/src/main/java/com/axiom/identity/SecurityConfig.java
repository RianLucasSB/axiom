package com.axiom.identity;

import java.io.IOException;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.session.autoconfigure.DefaultCookieSerializerCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/** Every endpoint requires a session, except the ones listed here (ADR-0004). */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthProperties properties,
            CookieCsrfTokenRepository csrfTokens, GoogleLoginSuccessHandler googleSuccess) throws Exception {
        http
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/health", "/api/auth/methods", "/api/auth/login",
                                "/api/auth/google/link").permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens))
                .requestCache(RequestCacheConfigurer::disable)
                .addFilterBefore(new AbsoluteSessionTimeoutFilter(properties.sessionAbsoluteTimeout()),
                        SecurityContextHolderFilter.class)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "unauthenticated"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, HttpStatus.FORBIDDEN, "forbidden")))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)));

        if (properties.google().enabled()) {
            http.oauth2Login(google -> google
                    .clientRegistrationRepository(
                            new InMemoryClientRegistrationRepository(googleRegistration(properties)))
                    .authorizationEndpoint(endpoint -> endpoint.baseUri("/api/oauth2/authorization"))
                    .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/login/oauth2/code/*"))
                    // Neither the Google authentication nor its tokens are kept.
                    .withObjectPostProcessor(neverSaveGoogleAuthentication())
                    .authorizedClientRepository(new DiscardingAuthorizedClientRepository())
                    .successHandler(googleSuccess)
                    .failureHandler((request, response, e) -> {
                        log.warn("Google login failed: {}", errorCode(e));
                        response.sendRedirect(properties.publicUrl() + "/login?error=google");
                    }));
        } else {
            log.info("Google login disabled: AXIOM_GOOGLE_CLIENT_ID/AXIOM_GOOGLE_CLIENT_SECRET not set");
        }
        return http.build();
    }

    @Bean
    DefaultCookieSerializerCustomizer sessionCookieCustomizer(AuthProperties properties) {
        return serializer -> serializer.setUseSecureCookie(properties.secureCookies());
    }

    /**
     * Set directly on the filter: {@code oauth2Login().securityContextRepository(...)} is overwritten by the shared
     * session repository, which would leave a rejected Google login authenticated in the session.
     */
    private static ObjectPostProcessor<OAuth2LoginAuthenticationFilter> neverSaveGoogleAuthentication() {
        return new ObjectPostProcessor<>() {
            @Override
            public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                filter.setSecurityContextRepository(new NullSecurityContextRepository());
                return filter;
            }
        };
    }

    /** Authorization Code with PKCE; {@code state} and {@code nonce} are generated and validated by Spring. */
    private static ClientRegistration googleRegistration(AuthProperties properties) {
        AuthProperties.Google google = properties.google();
        return ClientRegistration.withRegistrationId("google")
                .clientName("Google")
                .clientId(google.clientId())
                .clientSecret(google.clientSecret())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
                .redirectUri(properties.publicUrl() + "/api/login/oauth2/code/google")
                .scope("openid", "email", "profile")
                .issuerUri(google.issuerUri())
                .authorizationUri(google.authorizationUri())
                .tokenUri(google.tokenUri())
                .jwkSetUri(google.jwkSetUri())
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .build();
    }

    /** Only the code: the exception message may carry details of the token response. */
    private static String errorCode(AuthenticationException e) {
        return e instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode()
                : e.getClass().getSimpleName();
    }

    private static void writeError(HttpServletResponse response, HttpStatus status, String code)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"" + code + "\"}");
    }

    private static final class DiscardingAuthorizedClientRepository implements OAuth2AuthorizedClientRepository {

        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String clientRegistrationId,
                Authentication principal, HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
            // Discarded on purpose.
        }

        @Override
        public void removeAuthorizedClient(String clientRegistrationId, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
            // Nothing is stored.
        }
    }
}
