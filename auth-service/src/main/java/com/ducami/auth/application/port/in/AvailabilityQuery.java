package com.ducami.auth.application.port.in;

import com.ducami.auth.domain.model.LoginField;

public interface AvailabilityQuery {
    boolean available(LoginField field, String value);
}
