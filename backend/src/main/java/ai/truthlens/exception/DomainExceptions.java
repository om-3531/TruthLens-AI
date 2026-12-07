package ai.truthlens.exception;

import org.springframework.http.HttpStatus;

public final class DomainExceptions {

    private DomainExceptions() {}

    public static TruthLensException badRequest(String message) {
        return new TruthLensException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public static TruthLensException unauthorized(String message) {
        return new TruthLensException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }

    public static TruthLensException forbidden(String message) {
        return new TruthLensException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static TruthLensException notFound(String message) {
        return new TruthLensException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static TruthLensException conflict(String message) {
        return new TruthLensException(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public static TruthLensException rateLimited(String message) {
        return new TruthLensException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED", message);
    }

    public static TruthLensException externalFailure(String message) {
        return new TruthLensException(HttpStatus.BAD_GATEWAY, "EXTERNAL_SERVICE_ERROR", message);
    }
}

