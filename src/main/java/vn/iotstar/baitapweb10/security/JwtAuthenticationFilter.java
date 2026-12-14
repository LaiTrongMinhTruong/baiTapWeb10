package vn.iotstar.baitapweb10.security;

import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import vn.iotstar.baitapweb10.exception.TokenRevokedException;
import vn.iotstar.baitapweb10.repository.RefreshTokenRepository;
import vn.iotstar.baitapweb10.repository.RevokedAccessTokenRepository;
import vn.iotstar.baitapweb10.service.JwtService;

import java.io.IOException;
import java.time.Instant;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final RevokedAccessTokenRepository revokedAccessTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserDetailsService userDetailsService,
            RevokedAccessTokenRepository revokedAccessTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.revokedAccessTokenRepository = revokedAccessTokenRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            final String jwt = authHeader.substring(7).trim();
            final JWTClaimsSet claims = jwtService.parseAndValidate(jwt);
            final String jti = claims.getJWTID();

            if (revokedAccessTokenRepository.existsByJti(jti)) {
                throw new TokenRevokedException("Access token đã bị thu hồi. Vui lòng đăng nhập lại.");
            }

            final Object sidClaim = claims.getClaim("sid");
            if (sidClaim != null && !sidClaim.toString().isBlank()) {
                boolean sessionActive = refreshTokenRepository
                        .existsByFamilyIdAndRevokedAtIsNullAndExpiresAtAfter(sidClaim.toString(), Instant.now());
                if (!sessionActive) {
                    throw new TokenRevokedException("Phiên đăng nhập đã bị thu hồi hoặc hết hạn. Vui lòng đăng nhập lại.");
                }
            }

            final String userEmail = claims.getSubject();
            Authentication existingAuth = SecurityContextHolder.getContext().getAuthentication();

            if (userEmail != null && existingAuth == null) {
                UserDetails userDetails = userDetailsService.loadUserByUsername(userEmail);

                if (!userDetails.isAccountNonLocked()) {
                    throw new LockedException("Tài khoản của bạn đã bị khóa.");
                }
                if (!userDetails.isEnabled()) {
                    throw new DisabledException("Tài khoản chưa được kích hoạt.");
                }

                if (jwtService.isTokenValid(jwt, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    );
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }

            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            SecurityContextHolder.clearContext();
            handlerExceptionResolver.resolveException(request, response, null, exception);
        }
    }
}
