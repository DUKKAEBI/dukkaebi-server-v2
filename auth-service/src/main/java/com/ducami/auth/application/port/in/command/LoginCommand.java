package com.ducami.auth.application.port.in.command;

import com.ducami.auth.domain.model.LoginField;

public record LoginCommand(
    LoginField field,
    String value,
    String password
) {}
