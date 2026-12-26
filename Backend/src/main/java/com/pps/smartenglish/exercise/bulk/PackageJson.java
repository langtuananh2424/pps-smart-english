package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.Msg;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Đọc file JSON thành gói. Mapper riêng, chặn cả tài liệu, độ sâu lồng và chuỗi dài ngay lúc đọc (JSON bomb), và từ chối
 * trường lạ để mẫu cũ hoặc gõ sai tên không bị bỏ qua âm thầm. Lỗi nào cũng là 400, không bao giờ 500.
 */
@Component
class PackageJson {

    static final int MAX_DEPTH = 40;
    private static final int MAX_STRING = 200_000;
    private static final int MAX_NUMBER = 30;

    private final JsonMapper mapper;

    PackageJson(ImportProperties props) {
        var factory = new com.fasterxml.jackson.core.JsonFactory();
        factory.setStreamReadConstraints(constraints(MAX_DEPTH).maxDocumentLength(props.maxFileBytes()).build());
        this.mapper = JsonMapper.builder(factory).enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    }

    BankPackage read(byte[] data) {
        BankPackage pkg;
        try {
            pkg = mapper.readValue(data, BankPackage.class);
        } catch (UnrecognizedPropertyException e) {
            throw bad("import_unknown_field", abbreviate(e.getPropertyName()), at(e));
        } catch (JsonMappingException e) {
            throw bad("import_wrong_type", at(e));
        } catch (JsonProcessingException e) {
            throw bad("import_json_unreadable");
        } catch (IOException e) {
            throw bad("import_json_io");
        }
        if (pkg == null) {
            throw bad("import_json_empty");
        }
        requireFormat(pkg);
        return pkg;
    }

    /** Trần dùng chung với bước xác nhận (ConfirmBodyConverter), để gói không lọt qua đường đó với trần lỏng hơn. */
    static StreamReadConstraints.Builder constraints(int maxDepth) {
        return StreamReadConstraints.builder().maxNestingDepth(maxDepth).maxStringLength(MAX_STRING).maxNumberLength(MAX_NUMBER);
    }

    static void requireFormat(BankPackage pkg) {
        if (!BankPackage.FORMAT.equals(pkg.format())) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_format", BankPackage.FORMAT);
        }
    }

    private static Object at(JsonMappingException e) {
        String path = e.getPath().stream().map(r -> r.getFieldName() != null ? "." + r.getFieldName() : "[" + r.getIndex() + "]")
                .reduce("", String::concat);
        return path.isEmpty() ? "" : Msg.of("import_json_at", path.substring(path.startsWith(".") ? 1 : 0));
    }

    private static String abbreviate(String s) {
        return s.length() <= 60 ? s : s.substring(0, 60) + "…";
    }

    private static ApiException bad(String messageCode, Object... args) {
        return ApiException.of(HttpStatus.BAD_REQUEST, "import_json").message(messageCode, args);
    }
}
