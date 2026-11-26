package com.sgu.busticket.graphql;

import com.sgu.busticket.security.UnauthenticatedException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.convert.ConversionException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;

import java.time.format.DateTimeParseException;

// Trả đúng thông báo nghiệp vụ cho frontend thay vì INTERNAL_ERROR chung chung
@Component
public class GraphQlErrorResolver extends DataFetcherExceptionResolverAdapter {

    static final String INVALID_INPUT = "Dữ liệu gửi lên không hợp lệ!";
    static final String INVALID_DATE = "Ngày giờ không đúng định dạng!";
    static final String CONSTRAINT_VIOLATION = "Dữ liệu không hợp lệ (quá dài hoặc bị trùng), vui lòng kiểm tra lại!";

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof UnauthenticatedException) {
            return error(env, ErrorType.UNAUTHORIZED, ex.getMessage());
        }
        if (ex instanceof SecurityException) {
            return error(env, ErrorType.FORBIDDEN, ex.getMessage());
        }
        if (ex instanceof DateTimeParseException) {
            return error(env, ErrorType.BAD_REQUEST, INVALID_DATE);
        }
        if (ex instanceof BindException || ex instanceof ConversionException || ex instanceof TypeMismatchException) {
            return error(env, ErrorType.BAD_REQUEST, INVALID_INPUT);
        }
        if (ex instanceof DataIntegrityViolationException) {
            return error(env, ErrorType.BAD_REQUEST, CONSTRAINT_VIOLATION);
        }
        if (ex instanceof IllegalArgumentException || ex instanceof IllegalStateException) {
            return error(env, ErrorType.BAD_REQUEST, ex.getMessage());
        }
        return null;
    }

    private static GraphQLError error(DataFetchingEnvironment env, ErrorType type, String message) {
        return GraphqlErrorBuilder.newError(env).message(message).errorType(type).build();
    }
}
