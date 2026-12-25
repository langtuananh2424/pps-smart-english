package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.Card;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Audio, ảnh của thẻ là tham chiếu thư viện media; client chỉ nhận link ký ngắn hạn. */
@Component
class FlashcardMedia {

    private final MediaService media;

    FlashcardMedia(MediaService media) {
        this.media = media;
    }

    void requireImage(Long id) {
        if (id != null && !media.files(List.of(id)).containsKey(id)) {
            throw ApiException.invalid("imageAssetId", "flashcard_media_invalid");
        }
    }

    void requireAudio(Long id) {
        if (id != null && !media.audioUrls(List.of(id)).containsKey(id)) {
            throw ApiException.invalid("audioAssetId", "flashcard_media_invalid");
        }
    }

    List<Card> sign(List<Card> cards) {
        var audio = media.audioUrls(cards.stream().map(Card::audioAssetId).filter(Objects::nonNull).toList());
        var images = media.files(cards.stream().map(Card::imageAssetId).filter(Objects::nonNull).toList());
        return cards.stream().map(c -> {
            var image = c.imageAssetId() == null ? null : images.get(c.imageAssetId());
            return new Card(c.id(), c.word(), c.partOfSpeech(), c.pronunciation(), c.audioAssetId(), c.meaning(), c.example(),
                    c.imageAssetId(), c.audioAssetId() == null ? null : audio.get(c.audioAssetId()),
                    image == null ? null : image.url());
        }).toList();
    }
}
