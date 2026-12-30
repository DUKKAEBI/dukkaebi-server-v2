package com.ducami.auth.adapter.in.rest.dto.request;

import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.domain.model.LoginField;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    String loginId,
    @Email
    @Size(max = 254)
    String email,
    @NotBlank
    String password
) {
    @AssertTrue(message = "아이디와 이메일 중 하나만 입력해 주세요.")
    public boolean isIdentifierValid() {
        if (loginId != null) {
            return !loginId.isBlank() && email == null;
        }
        return email != null && !email.isBlank();
    }

    public LoginCommand toCommand() {
        return loginId != null
                ? new LoginCommand(LoginField.LOGIN_ID, loginId, password)
                : new LoginCommand(LoginField.EMAIL, email, password);
    }
}
