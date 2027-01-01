package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import org.springframework.stereotype.Component;

/** Chọn nghĩa: nhìn từ, chọn 1 trong 4 nghĩa. */
@Component
class MeaningChoiceBuilder extends ChoiceBuilder {

    @Override
    public Kind kind() {
        return Kind.MEANING_CHOICE;
    }

    @Override
    protected boolean usable(VocabCard card) {
        return true; // planner đã bỏ thẻ chưa có nghĩa
    }

    @Override
    protected String text(VocabCard card) {
        return card.card().meaning();
    }
}
