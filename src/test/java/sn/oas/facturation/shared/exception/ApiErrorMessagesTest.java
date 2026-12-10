package sn.oas.facturation.shared.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiErrorMessagesTest {

    @Test
    void unexpectedExceptionsDoNotExposeTheirInternalMessage() {
        RuntimeException exception = new RuntimeException("jdbc:postgresql://localhost/oas at /home/oas/Db.java:42");

        assertEquals(ApiErrorMessages.GENERIC, ApiErrorMessages.publicMessage(exception));
        org.junit.jupiter.api.Assertions.assertFalse(ApiErrorMessages.consumeCorrelationId().isBlank());
    }

    @Test
    void forbiddenErrorsHaveAStablePublicMessage() {
        assertEquals(ApiErrorMessages.FORBIDDEN,
                ApiErrorMessages.publicMessage(new ForbiddenException("internal permission detail")));
    }
}
