package com.example.opencourt.user.controller.advice;

import com.example.opencourt.user.controller.AdminUserController;
import com.example.opencourt.user.service.exception.RoleNotAssignableException;
import com.example.opencourt.user.service.exception.RoleNotRevocableException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = AdminUserController.class)
public class UserExceptionHandler {

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFoundException(UserNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problemDetail.setTitle("User not found");
        return problemDetail;
    }

    @ExceptionHandler(RoleNotAssignableException.class)
    public ProblemDetail handleRoleNotAssignableException(RoleNotAssignableException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("Role cannot be assigned");
        return problemDetail;
    }

    @ExceptionHandler(RoleNotRevocableException.class)
    public ProblemDetail handleRoleNotRevocableException(RoleNotRevocableException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("Role cannot be revoked");
        return problemDetail;
    }
}
