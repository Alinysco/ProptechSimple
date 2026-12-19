package ma.ensaj.proptech.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.LoginRequest;
import ma.ensaj.proptech.dto.response.LoginResponse;
import ma.ensaj.proptech.security.JwtService;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );
        return new LoginResponse(jwtService.generateToken(authentication), "Bearer", jwtService.getExpiration());
    }
}
