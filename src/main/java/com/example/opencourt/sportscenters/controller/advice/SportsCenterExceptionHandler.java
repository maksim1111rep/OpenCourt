package com.example.opencourt.sportscenters.controller.advice;

import com.example.opencourt.cities.service.exception.CityNotFoundException;
import com.example.opencourt.sportscenters.controller.SportsCenterController;
import com.example.opencourt.sportscenters.controller.etag.InvalidEntityTagException;
import com.example.opencourt.sportscenters.service.exception.CenterOwnerAdminAssignmentException;
import com.example.opencourt.sportscenters.service.exception.CourtNotFoundException;
import com.example.opencourt.sportscenters.service.exception.PhotoNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.user.service.exception.UserNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = SportsCenterController.class)
public class SportsCenterExceptionHandler {

    @ExceptionHandler(CenterOwnerAdminAssignmentException.class)
    public ProblemDetail handleCenterOwnerAdminAssignmentException(CenterOwnerAdminAssignmentException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problemDetail.setTitle("Center owner cannot be assigned as administrator");
        return problemDetail;
    }

    @ExceptionHandler(InvalidEntityTagException.class)
    public ProblemDetail handleInvalidEntityTagException(InvalidEntityTagException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("Invalid entity tag");
        return problemDetail;
    }

    @ExceptionHandler(SportsCenterVersionConflictException.class)
    public ProblemDetail handleSportsCenterVersionConflictException(SportsCenterVersionConflictException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED,
                exception.getMessage());
        problemDetail.setTitle("Sport center version conflict");
        return problemDetail;
    }

    @ExceptionHandler(SportsCenterVersionRequiredException.class)
    public ProblemDetail handleSportsCenterVersionRequiredException(SportsCenterVersionRequiredException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_REQUIRED,
                exception.getMessage());
        problemDetail.setTitle("Sport center version required");
        return problemDetail;
    }

    @ExceptionHandler(SportsCenterNotFoundException.class)
    public ProblemDetail handleSportsCenterNotFoundException(SportsCenterNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problemDetail.setTitle("Sports center not found");
        return problemDetail;
    }

    @ExceptionHandler(CourtNotFoundException.class)
    public ProblemDetail handleCourtNotFoundException(CourtNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problemDetail.setTitle("Court not found");
        return problemDetail;
    }

    @ExceptionHandler(PhotoNotFoundException.class)
    public ProblemDetail handlePhotoNotFoundException(PhotoNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problemDetail.setTitle("Photo not found");
        return problemDetail;
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ProblemDetail handleUserNotFoundException(UserNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("User not found");
        return problemDetail;
    }

    @ExceptionHandler(CityNotFoundException.class)
    public ProblemDetail handleCityNotFoundException(CityNotFoundException exception) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("City not found");
        return problemDetail;
    }
}
