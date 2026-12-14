
package com.api.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger =
        LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(
        MethodArgumentNotValidException exception,
        HttpServletRequest request
    ) {

        Map<String, String> details = new LinkedHashMap<>();

        exception.getBindingResult()
            .getFieldErrors()
            .forEach(error ->
                details.put(
                    error.getField(),
                    "Invalid field value"
                )
            );

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Request validation failed",
            request,
            details
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
        ConstraintViolationException exception,
        HttpServletRequest request
    ) {

        Map<String, String> details = new LinkedHashMap<>();

        exception.getConstraintViolations()
            .forEach(violation ->
                details.put(
                    violation.getPropertyPath().toString(),
                    "Invalid value"
                )
            );

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Constraint validation failed",
            request,
            details
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleInvalidJson(
        HttpMessageNotReadableException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Invalid request body",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(
        MethodArgumentTypeMismatchException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Invalid request parameter",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatus(
        ResponseStatusException exception,
        HttpServletRequest request
    ) {

        HttpStatus status = HttpStatus.resolve(
            exception.getStatusCode().value()
        );

        if (status == null) {

            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }

        String message = switch (status) {

            case BAD_REQUEST -> "Invalid request";
            case UNAUTHORIZED -> "Authentication required";
            case FORBIDDEN -> "Access denied";
            case NOT_FOUND -> "Resource not found";
            case CONFLICT -> "Operation conflicts with current resource state";
            case NOT_IMPLEMENTED -> "Feature not implemented";
            case SERVICE_UNAVAILABLE -> "Service temporarily unavailable";
            default -> status.getReasonPhrase();
        };

        return buildResponse(
            status,
            message,
            request,
            Map.of()
        );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(
        AuthenticationException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.UNAUTHORIZED,
            "Authentication required or invalid credentials",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(
        AccessDeniedException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.FORBIDDEN,
            "Access denied",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(
        NoResourceFoundException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.NOT_FOUND,
            "Resource not found",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiError> handleBusiness(
        BusinessException exception,
        HttpServletRequest request
    ) {

        return buildResponse(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "Business rule violation",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(ExternalIntegrationException.class)
    public ResponseEntity<ApiError> handleExternalIntegration(
        ExternalIntegrationException exception,
        HttpServletRequest request
    ) {

        logger.warn(
            "External integration failure: {}",
            exception.getClass().getSimpleName()
        );

        return buildResponse(
            HttpStatus.BAD_GATEWAY,
            "External service communication failed",
            request,
            Map.of()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(
        Exception exception,
        HttpServletRequest request
    ) {

        logger.error(
            "Unexpected API error: {}",
            exception.getClass().getSimpleName()
        );

        return buildResponse(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "An unexpected internal error occurred",
            request,
            Map.of()
        );
    }

    private ResponseEntity<ApiError> buildResponse(
        HttpStatus status,
        String message,
        HttpServletRequest request,
        Map<String, String> details
    ) {

        ApiError error = new ApiError(
            Instant.now(),
            status.value(),
            status.getReasonPhrase(),
            message,
            request.getRequestURI(),
            details
        );

        return ResponseEntity
            .status(status)
            .body(error);
    }
}
