package com.outbroker.security;

import com.outbroker.entity.User;
import com.outbroker.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, UserRepository userRepository) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            try {
                Claims claims = jwtTokenProvider.parseAndValidate(token);
                if ("ACCESS".equals(claims.get("type", String.class))) {
                    String audience = claims.get("aud", String.class);
                    boolean isAdminRoute = request.getRequestURI().startsWith("/api/v1/admin/");
                    Long userId = Long.parseLong(claims.getSubject());
                    Optional<User> optUser = userRepository.findById(userId);
                    if (optUser.isPresent() && "ACTIVE".equalsIgnoreCase(optUser.get().getStatus())) {
                        User user = optUser.get();
                        String role = user.getRole().toUpperCase();
                        boolean audienceValid = isAdminRoute
                                ? (JwtTokenProvider.AUDIENCE_ADMIN.equals(audience) && "ADMIN".equals(role))
                                : (JwtTokenProvider.AUDIENCE_CUSTOMER.equals(audience) || JwtTokenProvider.AUDIENCE_ADMIN.equals(audience));
                        if (audienceValid) {
                            SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + role);
                            UsernamePasswordAuthenticationToken auth =
                                    new UsernamePasswordAuthenticationToken(user.getId(), null, List.of(authority));
                            SecurityContextHolder.getContext().setAuthentication(auth);
                        }
                    }
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
