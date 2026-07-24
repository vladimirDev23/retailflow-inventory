package dev.retailflow.inventory.api;

import dev.retailflow.inventory.domain.BusinessRuleViolation;
import dev.retailflow.inventory.domain.ConflictException;
import dev.retailflow.inventory.domain.EntityNotFoundException;
import dev.retailflow.inventory.infrastructure.web.CorrelationIdFilter;
import jakarta.persistence.OptimisticLockException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    ProblemDetail notFound(EntityNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.code(), exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException exception) {
        return problem(HttpStatus.CONFLICT, exception.code(), exception.getMessage());
    }

    @ExceptionHandler(BusinessRuleViolation.class)
    ProblemDetail businessRule(BusinessRuleViolation exception) {
        return problem(
                HttpStatus.UNPROCESSABLE_ENTITY, exception.code(), exception.getMessage());
    }

    @ExceptionHandler({
        ObjectOptimisticLockingFailureException.class,
        OptimisticLockException.class
    })
    ProblemDetail concurrentUpdate(RuntimeException exception) {
        return problem(
                HttpStatus.CONFLICT,
                "concurrent_stock_update",
                "Inventory changed concurrently; retry with the same idempotency key");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail dataConflict(DataIntegrityViolationException exception) {
        return problem(
                HttpStatus.CONFLICT,
                "data_conflict",
                "The request conflicts with the current persisted state");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidBody(MethodArgumentNotValidException exception) {
        ProblemDetail problem =
                problem(HttpStatus.BAD_REQUEST, "validation_failed", "Request validation failed");
        List<Map<String, String>> fields =
                exception.getBindingResult().getFieldErrors().stream()
                        .map(error -> Map.of(
                                "field", error.getField(),
                                "message",
                                        error.getDefaultMessage() == null
                                                ? "Invalid value"
                                                : error.getDefaultMessage()))
                        .toList();
        problem.setProperty("errors", fields);
        return problem;
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail invalidMethodArguments(HandlerMethodValidationException exception) {
        return problem(
                HttpStatus.BAD_REQUEST, "validation_failed", "Request validation failed");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalidArgument(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid_request", exception.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setType(URI.create("urn:retailflow:problem:" + code));
        problem.setProperty("code", code);
        problem.setProperty("correlationId", CorrelationIdFilter.current());
        return problem;
    }
}

