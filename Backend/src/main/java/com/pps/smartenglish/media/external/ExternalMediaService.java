package com.pps.smartenglish.media.external;

import com.pps.smartenglish.catalog.service.YoutubeRef;
import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.media.domain.MediaAsset;
import com.pps.smartenglish.media.repository.MediaAssetRepository;
import com.pps.smartenglish.media.service.ImageConverter;
import com.pps.smartenglish.media.service.MediaNames;
import com.pps.smartenglish.media.service.MediaSniffer;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * PR 7d (D-204 Q1): người soạn dán link vào thư viện media và nhận mã như file tải lên.
 * <ul>
 *   <li>Link YouTube: chỉ lưu mã video (như video nhóm, D-156), không tải gì.</li>
 *   <li>Link ảnh, audio: {@link ExternalFetcher} tải về một lần (chặn SSRF), loại file theo chữ ký đầu file. Ảnh đổi WebP như ảnh tải
 *       lên; audio lưu nguyên. Câu hỏi chỉ giữ mã media nên link gốc chết hay đổi nội dung cũng không ảnh hưởng học viên.</li>
 * </ul>
 */
@Service
public class ExternalMediaService {

    private static final String WEBP = "image/webp";
    /** Major brand của M4A/MP4 nhận làm audio; ftyp của ảnh HEIC/AVIF (heic, mif1, avif...) không nằm trong đây. */
    private static final Set<String> AUDIO_MP4_BRANDS = Set.of("M4A ", "M4B ", "M4P ", "mp41", "mp42", "isom", "iso2", "dash");

    private final ExternalFetcher fetcher;
    private final MediaAssetRepository assets;
    private final ObjectStorage storage;
    private final ImageConverter converter;
    private final MediaProperties props;

    ExternalMediaService(ExternalFetcher fetcher, MediaAssetRepository assets, ObjectStorage storage, ImageConverter converter,
                         MediaProperties props) {
        this.fetcher = fetcher;
        this.assets = assets;
        this.storage = storage;
        this.converter = converter;
        this.props = props;
    }

    public MediaAsset add(long userId, String rawUrl, String name, Integer durationSec) {
        String label = MediaNames.clean(name);
        if (YoutubeRef.isYoutubeLink(rawUrl)) {
            String id = YoutubeRef.normalize(rawUrl, "url");
            return assets.save(MediaAsset.youtube(userId, id, durationSec == null ? null : durationSec * 1000,
                    label != null ? label : "YouTube " + id));
        }
        if (durationSec != null) {
            throw ApiException.validation("durationSec", "Chỉ nhập độ dài cho link YouTube");
        }
        URI uri = fetcher.parse(rawUrl);
        var fetched = fetcher.fetch(uri, props.external().maxBytes());
        byte[] body = fetched.body();
        String source = uri.toString();
        String fileName = label != null ? label : nameFrom(fetched.finalUri());
        if (MediaSniffer.image(body) != null) {
            return saveImage(userId, source, fileName, body);
        }
        String audio = MediaSniffer.audio(body);
        if (audio != null && (!"audio/mp4".equals(audio) || isAudioMp4(body))) {
            String key = "media/audio/" + UUID.randomUUID();
            storage.put(key, body, audio);
            return assets.save(MediaAsset.externalAudio(userId, source, fileName, key, audio, body.length));
        }
        throw bad("external_type_unsupported", "Link không trỏ tới ảnh (JPEG, PNG, GIF, WebP) hoặc audio (MP3, M4A, WAV, OGG)");
    }

    private static boolean isAudioMp4(byte[] b) {
        return b.length >= 12 && AUDIO_MP4_BRANDS.contains(new String(b, 8, 4, StandardCharsets.ISO_8859_1));
    }

    private MediaAsset saveImage(long userId, String source, String fileName, byte[] body) {
        if (body.length > props.image().maxUploadBytes()) {
            throw bad("external_too_large", "Ảnh vượt " + props.image().maxUploadBytes() / 1024 / 1024 + " MB");
        }
        ImageConverter.Converted out;
        try {
            out = converter.convert(body);
        } catch (ImageConverter.InvalidImageException e) {
            throw bad("image_invalid", e.getMessage());
        }
        String key = "media/images/" + UUID.randomUUID() + ".webp";
        storage.put(key, out.webp(), WEBP);
        return assets.save(MediaAsset.externalImage(userId, source, fileName, key, WEBP, out.webp().length, out.width(), out.height()));
    }

    /** Tên file từ đoạn cuối đường dẫn (giải mã %xx), không có thì tên máy chủ. */
    static String nameFrom(URI uri) {
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        String last = path.substring(path.lastIndexOf('/') + 1);
        String decoded;
        try {
            decoded = URLDecoder.decode(last.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            decoded = last;
        }
        String n = MediaNames.clean(decoded);
        return n != null ? n : MediaNames.clean(uri.getHost());
    }

    private static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}
