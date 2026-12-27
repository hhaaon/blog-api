package com.hao.blog.common.exception;

import com.hao.blog.post.application.PostAccessDeniedException;
import com.hao.blog.post.application.PostConflictException;
import com.hao.blog.post.application.PostNotFoundException;
import com.hao.blog.project.application.ProjectConflictException;
import com.hao.blog.project.application.ProjectNotFoundException;
import com.hao.blog.user.application.DuplicateEmailException;
import com.hao.blog.user.application.InvalidCredentialsException;
import com.hao.blog.user.application.RegistrationClosedException;
import com.hao.blog.user.application.TooManyAttemptsException;
import com.hao.blog.user.application.WrongPasswordException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(PostNotFoundException.class)
    ResponseEntity<ErrorResponse> handlePostNotFound(
            PostNotFoundException exception
    ) {
        return error(
                HttpStatus.NOT_FOUND,
                "POST_NOT_FOUND",
                exception.getMessage()
        );
    }

    @ExceptionHandler(PostAccessDeniedException.class)
    ResponseEntity<ErrorResponse> handlePostAccessDenied() {
        return error(
                HttpStatus.FORBIDDEN,
                "POST_ACCESS_DENIED",
                "Post access denied"
        );
    }

    /** The second type covers two changes saved at the same moment. */
    @ExceptionHandler({
            PostConflictException.class,
            OptimisticLockingFailureException.class
    })
    ResponseEntity<ErrorResponse> handlePostConflict() {
        return error(
                HttpStatus.CONFLICT,
                "POST_CONFLICT",
                "The post was changed after you opened it"
        );
    }

    @ExceptionHandler(ProjectNotFoundException.class)
    ResponseEntity<ErrorResponse> handleProjectNotFound(
            ProjectNotFoundException exception
    ) {
        return error(
                HttpStatus.NOT_FOUND,
                "PROJECT_NOT_FOUND",
                exception.getMessage()
        );
    }

    @ExceptionHandler(ProjectConflictException.class)
    ResponseEntity<ErrorResponse> handleProjectConflict(
            ProjectConflictException exception
    ) {
        return error(
                HttpStatus.CONFLICT,
                "PROJECT_CONFLICT",
                exception.getMessage()
        );
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ErrorResponse> handleDuplicateEmail(
            DuplicateEmailException exception
    ) {
        return error(
                HttpStatus.CONFLICT,
                "DUPLICATE_EMAIL",
                exception.getMessage()
        );
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ResponseEntity<ErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException exception
    ) {
        return error(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CREDENTIALS",
                exception.getMessage()
        );
    }

    @ExceptionHandler(WrongPasswordException.class)
    ResponseEntity<ErrorResponse> handleWrongPassword(
            WrongPasswordException exception
    ) {
        return error(
                HttpStatus.BAD_REQUEST,
                "WRONG_PASSWORD",
                exception.getMessage()
        );
    }

    @ExceptionHandler(RegistrationClosedException.class)
    ResponseEntity<ErrorResponse> handleRegistrationClosed(
            RegistrationClosedException exception
    ) {
        return error(
                HttpStatus.FORBIDDEN,
                "REGISTRATION_CLOSED",
                exception.getMessage()
        );
    }

    @ExceptionHandler(TooManyAttemptsException.class)
    ResponseEntity<ErrorResponse> handleTooManyAttempts(
            TooManyAttemptsException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .header(
                        HttpHeaders.RETRY_AFTER,
                        String.valueOf(exception.retryAfter().toSeconds() + 1)
                )
                .body(new ErrorResponse(
                        "TOO_MANY_ATTEMPTS",
                        exception.getMessage()
                ));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
        logger.error("Request failed unexpectedly", exception);

        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "Something went wrong on the server"
        );
    }

    /** Invalid fields in a request body. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> errors = new HashMap<>();

        for (FieldError error :
                exception.getBindingResult().getFieldErrors()) {

            errors.putIfAbsent(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        return validationFailed(errors);
    }

    /** Invalid query parameters, such as a page size that is too large. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> errors = new HashMap<>();

        for (ParameterValidationResult result :
                exception.getParameterValidationResults()) {

            errors.putIfAbsent(
                    result.getMethodParameter().getParameterName(),
                    result.getResolvableErrors()
                            .getFirst()
                            .getDefaultMessage()
            );
        }

        return validationFailed(errors);
    }

    /** Everything else Spring MVC rejects, such as malformed JSON. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ResponseEntity<Object> response = super.handleExceptionInternal(
                exception,
                body,
                headers,
                status,
                request
        );

        if (response != null
                && response.getBody() instanceof ProblemDetail problem) {

            return new ResponseEntity<>(
                    new ErrorResponse(
                            HttpStatus.valueOf(status.value()).name(),
                            problem.getDetail()
                    ),
                    headers,
                    status
            );
        }

        return response;
    }

    private static ResponseEntity<Object> validationFailed(
            Map<String, String> errors
    ) {
        return ResponseEntity
                .badRequest()
                .body(new ValidationErrorResponse(
                        "VALIDATION_FAILED",
                        errors
                ));
    }

    private static ResponseEntity<ErrorResponse> error(
            HttpStatus status,
            String code,
            String message
    ) {
        return ResponseEntity
                .status(status)
                .body(new ErrorResponse(code, message));
    }
}
