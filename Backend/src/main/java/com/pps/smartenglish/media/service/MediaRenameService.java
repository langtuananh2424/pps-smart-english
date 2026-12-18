package com.pps.smartenglish.media.service;

import com.pps.smartenglish.media.domain.MediaAsset;
import com.pps.smartenglish.media.dto.MediaDtos.LibraryItem;
import com.pps.smartenglish.media.repository.MediaAssetRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-ADM-02, FR-ADM-05: đổi tên hiển thị của media. Tên chỉ để tìm và đọc, nên không ảnh hưởng khóa kho. */
@Service
public class MediaRenameService {

    static final int MAX_NAME = 200;
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\p{Cf}]");

    private final MediaAssetRepository assets;
    private final MediaLibraryService library;
    private final AuditRecorder audit;

    MediaRenameService(MediaAssetRepository assets, MediaLibraryService library, AuditRecorder audit) {
        this.assets = assets;
        this.library = library;
        this.audit = audit;
    }

    @Transactional
    public LibraryItem rename(long id, String raw) {
        String name = raw == null ? "" : raw.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > MAX_NAME) {
            throw ApiException.validation("name", "Tên phải từ 1 đến " + MAX_NAME + " ký tự");
        }
        if (CONTROL.matcher(name).find()) {
            throw ApiException.validation("name", "Tên chứa ký tự điều khiển");
        }
        var asset = assets.findById(id).filter(MediaAsset::isReady)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "media_not_found", "Không tìm thấy media"));
        String old = asset.getOriginalName();
        asset.rename(name);
        audit.record("UPDATE", "MEDIA", id, Map.of("name", old == null ? "" : old), Map.of("name", name));
        return library.item(asset);
    }
}
