package dev.sonnymba.vtp.showcase.playground;

import org.springframework.http.HttpStatus;

public class PlaygroundLimitException extends RuntimeException {

    private final HttpStatus status;

    public PlaygroundLimitException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
