package com.tutorhub.config;

import com.tutorhub.auth.service.JwtService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.service.AccessService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Turns a valid JWT into a {@link CurrentUser} whose organization and role come from the database.
 * An invalid token leaves the request anonymous (401 later); a locked account is remembered as a 403.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String DENIAL_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".denial";
    private static final String PREFIX = "Bearer ";

    private final JwtService jwt;
    private final AccessService access;

    public JwtAuthenticationFilter(JwtService jwt, AccessService access) {
        this.jwt = jwt;
        this.access = access;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(PREFIX)) {
            try {
                authenticate(jwt.verify(header.substring(PREFIX.length())));
            } catch (JwtException ex) {
                logger.debug("Rejected access token: " + ex.getMessage());
            } catch (ApiException ex) {
                request.setAttribute(DENIAL_ATTRIBUTE, ex);
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(Jwt token) {
        String membershipId = token.getClaimAsString(JwtService.MEMBERSHIP_CLAIM);
        CurrentUser user = access.resolve(UUID.fromString(token.getSubject()),
                membershipId == null ? null : UUID.fromString(membershipId));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()))));
        SecurityContextHolder.setContext(context);
    }
}
