package ma.ensaj.proptech.security;

import java.util.HashSet;
import java.util.Set;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.service.IdentiteExterneService;

@Service
@RequiredArgsConstructor
public class CustomOidcUserService extends OidcUserService {

    private final IdentiteExterneService identiteExterneService;

    @Override
    public OidcUser loadUser(OidcUserRequest request) {
        OidcUser oidcUser = super.loadUser(request);
        String role = identiteExterneService.authenticate(
            oidcUser.getIssuer().toString(),
            oidcUser.getSubject(),
            oidcUser.getEmail(),
            Boolean.TRUE.equals(oidcUser.getEmailVerified())
        );

        Set<GrantedAuthority> authorities = new HashSet<>(oidcUser.getAuthorities());
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo(), "email");
    }
}
