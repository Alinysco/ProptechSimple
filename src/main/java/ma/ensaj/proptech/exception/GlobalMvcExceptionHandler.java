package ma.ensaj.proptech.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.ModelAndView;

import jakarta.validation.ConstraintViolationException;

/**
 * Gestionnaire global unique pour toutes les pages web MVC (Thymeleaf).
 */
@ControllerAdvice(basePackages = "ma.ensaj.proptech.controller.mvc")
public class GlobalMvcExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public ModelAndView handleForbidden() {
        return errorView(HttpStatus.FORBIDDEN, "Vous ne disposez pas des autorisations nécessaires.");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView handleNotFound(ResourceNotFoundException ex) {
        String message = (ex.getMessage() != null && !ex.getMessage().isBlank())
            ? ex.getMessage()
            : "La ressource demandée est introuvable.";
        return errorView(HttpStatus.NOT_FOUND, message);
    }

    @ExceptionHandler(BusinessException.class)
    public ModelAndView handleBusiness(BusinessException ex) {
        return errorView(ex.getStatus(), ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView handleMaxUpload() {
        return errorView(HttpStatus.PAYLOAD_TOO_LARGE, "Le fichier dépasse la taille maximale autorisée.");
    }

    @ExceptionHandler({
        BindException.class,
        HandlerMethodValidationException.class,
        ConstraintViolationException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class,
        MissingServletRequestPartException.class,
        IllegalArgumentException.class
    })
    public ModelAndView handleBadRequest(Exception ex) {
        String message = (ex instanceof IllegalArgumentException && ex.getMessage() != null && !ex.getMessage().isBlank())
            ? ex.getMessage()
            : "La requête ou le fichier est invalide. Vérifiez les champs saisis.";
        return errorView(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleInternalError() {
        return errorView(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue. Veuillez réessayer plus tard.");
    }

    private ModelAndView errorView(HttpStatus status, String message) {
        ModelAndView mav = new ModelAndView("error/status");
        mav.addObject("code", status.value());
        mav.addObject("message", message);
        mav.setStatus(status);
        return mav;
    }
}
