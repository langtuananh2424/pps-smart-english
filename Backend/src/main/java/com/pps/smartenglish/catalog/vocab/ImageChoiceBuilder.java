package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import org.springframework.stereotype.Component;

/** Chọn ảnh: nhìn từ, chọn 1 trong 4 ảnh. Chữ của lựa chọn là nghĩa, web dùng làm mô tả ảnh. */
@Component
class ImageChoiceBuilder extends ChoiceBuilder {

    @Override
    public Kind kind() {
        return Kind.IMAGE_CHOICE;
    }

    @Override
    protected boolean usable(VocabCard card) {
        return card.card().imageAssetId() != null;
    }

    @Override
    protected boolean compatible(VocabCard a, VocabCard b) {
        return a.distinctFrom(b) && !a.card().imageAssetId().equals(b.card().imageAssetId());
    }

    @Override
    protected String text(VocabCard card) {
        return card.card().meaning();
    }

    @Override
    protected Long image(VocabCard card) {
        return card.card().imageAssetId();
    }
}
