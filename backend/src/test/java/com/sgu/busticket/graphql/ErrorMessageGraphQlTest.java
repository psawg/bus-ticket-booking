package com.sgu.busticket.graphql;

import com.sgu.busticket.support.GraphQlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

import java.util.Map;
import java.util.UUID;

// Dữ liệu sai định dạng phải trả lỗi BAD_REQUEST có thông báo tiếng Việt dễ hiểu, không phải "INTERNAL_ERROR for <uuid>"
class ErrorMessageGraphQlTest extends GraphQlTestSupport {

    @Test
    void nonNumericId_isBadRequest() {
        graphQl(null).document("query($id: ID!) { tripById(id: $id) { id } }").variable("id", "abc").execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && "Dữ liệu gửi lên không hợp lệ!".equals(e.getMessage()));
    }

    @Test
    void badDateFormat_isBadRequest() {
        String token = registerCustomer("date_" + UUID.randomUUID().toString().substring(0, 8), "matkhau1");
        graphQl(token).document("mutation($in: ProfileInput!) { updateProfile(input: $in) { id } }")
                .variable("in", Map.of("fullName", "Ngày Sai", "dateOfBirth", "31/12/2000"))
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && "Ngày giờ không đúng định dạng!".equals(e.getMessage()));
    }

    @Test
    void valueTooLongForColumn_isBadRequest() {
        String token = registerCustomer("long_" + UUID.randomUUID().toString().substring(0, 8), "matkhau1");
        graphQl(token).document("mutation($in: ProfileInput!) { updateProfile(input: $in) { id } }")
                .variable("in", Map.of("fullName", "Số Quá Dài", "phone", "0".repeat(40)))
                .execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.BAD_REQUEST
                        && e.getMessage().startsWith("Dữ liệu không hợp lệ"));
    }

    @Test
    void registerUsernameTooLong_hasSpecificMessage() {
        graphQl(null).document("mutation($in: RegisterInput!) { register(input: $in) { token } }")
                .variable("in", Map.of("username", "u".repeat(51), "password", "matkhau1", "fullName", "Tên Dài"))
                .execute()
                .errors().expect(e -> "Tên đăng nhập tối đa 50 ký tự!".equals(e.getMessage()));
    }
}
