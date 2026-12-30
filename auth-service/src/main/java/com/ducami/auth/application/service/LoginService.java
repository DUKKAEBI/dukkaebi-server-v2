package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.CREDENTIALS_INVALID;

import com.ducami.auth.application.port.in.LoginUseCase;
import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.domain.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginService implements LoginUseCase {
    private final LoadUserPort loadUserPort;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    @Override
    @Transactional
    public TokenResult login(LoginCommand command) {
        var account =
                switch (command.field()) {
                    case LOGIN_ID -> loadUserPort.findByLoginIdForUpdate(command.value());
                    case EMAIL ->
                            loadUserPort.findByEmailForUpdate(User.normalizeEmail(command.value()));
                };
        var user = account.orElseThrow(CREDENTIALS_INVALID::failure);
        if (!passwordEncoder.matches(command.password(), user.password())) {
            throw CREDENTIALS_INVALID.failure();
        }
        return tokenService.issue(user.id());
    }
}
