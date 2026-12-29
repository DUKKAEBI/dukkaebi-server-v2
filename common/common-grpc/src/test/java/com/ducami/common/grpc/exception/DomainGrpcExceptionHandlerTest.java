package com.ducami.common.grpc.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ducami.common.core.exception.DomainException;
import com.ducami.common.core.exception.StatusCode;
import io.grpc.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DomainGrpcExceptionHandlerTest {
    private final DomainGrpcExceptionHandler handler = new DomainGrpcExceptionHandler();

    @ParameterizedTest
    @CsvSource({
        "400, INVALID_ARGUMENT",
        "401, UNAUTHENTICATED",
        "403, PERMISSION_DENIED",
        "404, NOT_FOUND",
        "409, FAILED_PRECONDITION",
        "413, RESOURCE_EXHAUSTED",
        "429, RESOURCE_EXHAUSTED",
        "503, UNAVAILABLE",
        "504, DEADLINE_EXCEEDED",
        "500, INTERNAL",
        "599, INTERNAL"
    })
    void mapsStatusWithoutExposingDomainDetails(int http, Status.Code expected) {
        var status = mock(StatusCode.class);
        when(status.getStatus()).thenReturn(http);
        var error = DomainException.of(status, "internal diagnostic");

        var result = handler.handleException(error);

        assertThat(result).isNotNull();
        assertThat(result.getStatus().getCode()).isEqualTo(expected);
        assertThat(result.getStatus().getDescription()).isNull();
    }

    @Test
    void leavesNonDomainFailuresToOtherHandlers() {
        assertThat(handler.handleException(new IllegalStateException())).isNull();
    }
}
