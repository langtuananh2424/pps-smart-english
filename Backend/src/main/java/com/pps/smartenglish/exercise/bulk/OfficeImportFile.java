package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.function.BiFunction;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageRelationshipTypes;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.xwpf.usermodel.XWPFRelation;
import org.springframework.http.HttpStatus;

final class OfficeImportFile {

    private OfficeImportFile() {}

    static <T> T read(byte[] data, ImportProperties props, BiFunction<OPCPackage, Boolean, T> reader) {
        if (data.length > props.maxFileBytes()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_file_too_large")
                    .message("import_file_too_large_kb", props.maxFileBytes() / 1024);
        }
        ZipSecureFile.setMinInflateRatio(props.minInflateRatio());
        ZipSecureFile.setMaxEntrySize(props.maxEntryBytes());
        try {
            if (FileMagic.valueOf(data) == FileMagic.OLE2) {
                rejectLegacyOrEncrypted(data);
            }
            OpcPrecheck.check(data, props); // trước khi mở: mở gói đã dựng DOM
            try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(data))) {
                // Không phải Word thì giao ExcelSource như trước: nó tự từ chối gói không phải bảng tính (kể cả Strict, .xlsm vẫn đọc).
                boolean word = pkg.getPartsByRelationshipType(PackageRelationshipTypes.CORE_DOCUMENT).stream()
                        .anyMatch(p -> XWPFRelation.DOCUMENT.getContentType().equals(p.getContentType()));
                return reader.apply(pkg, word);
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw invalid();
        }
    }

    private static void rejectLegacyOrEncrypted(byte[] data) throws IOException {
        try (var fs = new POIFSFileSystem(new ByteArrayInputStream(data))) {
            if (fs.getRoot().hasEntry("EncryptedPackage")) {
                throw invalid().message("import_office_encrypted");
            }
            if (fs.getRoot().hasEntry("WordDocument")) {
                throw invalid().message("import_word_legacy");
            }
        }
        throw invalid();
    }

    static ApiException invalid() {
        return ApiException.of(HttpStatus.BAD_REQUEST, "import_file_invalid").message("import_office_file_invalid");
    }
}
