package com.ducami.auth.adapter.in.rest.dto.request;

import com.ducami.auth.domain.model.LoginField;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CheckAvailabilityRequest(
    @NotNull
    LoginField field,
    @NotBlank
    @Size(max = 254)
    String value
) {}
