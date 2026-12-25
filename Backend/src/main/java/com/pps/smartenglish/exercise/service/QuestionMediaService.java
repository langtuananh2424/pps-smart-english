package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionMedia;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.MediaInput;
import com.pps.smartenglish.exercise.dto.QuestionMediaDtos.QuestionMediaView;
import com.pps.smartenglish.exercise.repository.QuestionMediaRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.media.dto.MediaDtos;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-134: ảnh của câu hỏi. Người soạn thay cả danh sách; người học và CMS đọc qua forQuestions (một truy vấn cho cả bộ). */
@Service
public class QuestionMediaService {

    private final QuestionMediaRepository links;
    private final QuestionRepository questions;
    private final MediaService media;
    private final MediaProperties props;
    private final AuditRecorder audit;

    private final CmsBankAccess access;

    QuestionMediaService(QuestionMediaRepository links, QuestionRepository questions, MediaService media, MediaProperties props,
                         AuditRecorder audit, CmsBankAccess access) {
        this.access = access;
        this.links = links;
        this.questions = questions;
        this.media = media;
        this.props = props;
        this.audit = audit;
    }

    @Transactional
    public List<QuestionMediaView> replace(long questionId, List<MediaInput> items) {
        var question = questions.findById(questionId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "question_not_found"));
        access.lockBank(question.getBankId(), "question_not_found");
        var ids = check(items);
        var before = forQuestions(List.of(questionId)).getOrDefault(questionId, List.of());
        set(questionId, items);
        var after = forQuestions(List.of(questionId)).getOrDefault(questionId, List.of());
        audit.record("UPDATE", "QUESTION_MEDIA", questionId, ids(before), ids(after));
        return after;
    }

    /** Kiểm danh sách ảnh (số lượng, trùng, READY); trả các id. Dùng chung với nhập hàng loạt. */
    public List<Long> check(List<MediaInput> items) {
        if (items.size() > props.maxPerQuestion()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "too_many_images", props.maxPerQuestion());
        }
        var ids = items.stream().map(MediaInput::assetId).toList();
        if (new HashSet<>(ids).size() != ids.size()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "duplicate_image");
        }
        media.requireImages(ids);
        return ids;
    }

    /** Thay toàn bộ liên kết ảnh của câu, không kiểm và không ghi nhật ký (người gọi đã check). */
    @Transactional
    public void set(long questionId, List<MediaInput> items) {
        links.deleteByQuestionId(questionId);
        links.flush();
        links.saveAll(IntStream.range(0, items.size()).mapToObj(i -> {
            var m = items.get(i);
            return new QuestionMedia(questionId, m.assetId(), m.role(), m.displaySize(), m.altText(), i);
        }).toList());
        links.flush();
    }

    /** Liên kết ảnh đang lưu theo câu, đúng thứ tự hiển thị (so sánh và ảnh chụp khi nhập lại). */
    @Transactional(readOnly = true)
    public Map<Long, List<MediaInput>> stored(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        return links.findByQuestionIdInOrderByQuestionIdAscSortOrderAscIdAsc(questionIds).stream().collect(Collectors.groupingBy(
                QuestionMedia::getQuestionId, java.util.LinkedHashMap::new,
                Collectors.mapping(r -> new MediaInput(r.getAssetId(), r.getRole(), r.getDisplaySize(), r.getAltText()), Collectors.toList())));
    }

    @Transactional(readOnly = true)
    public Map<Long, List<QuestionMediaView>> forQuestions(Collection<Long> questionIds) {
        return views(questionIds, media::files);
    }

    @Transactional(readOnly = true)
    public Map<Long, List<QuestionMediaView>> forQuestions(Collection<Long> questionIds, Duration linkTtl) {
        return views(questionIds, ids -> media.files(ids, linkTtl));
    }

    private Map<Long, List<QuestionMediaView>> views(Collection<Long> questionIds,
                                                     Function<List<Long>, Map<Long, MediaDtos.MediaFile>> signFiles) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }
        var rows = links.findByQuestionIdInOrderByQuestionIdAscSortOrderAscIdAsc(questionIds);
        var files = signFiles.apply(rows.stream().map(QuestionMedia::getAssetId).toList());
        return rows.stream().filter(r -> files.containsKey(r.getAssetId())).collect(Collectors.groupingBy(
                QuestionMedia::getQuestionId, java.util.LinkedHashMap::new, Collectors.mapping(r -> {
                    var f = files.get(r.getAssetId());
                    return new QuestionMediaView(f.id(), f.url(), f.width(), f.height(), r.getRole(), r.getDisplaySize(), r.getAltText());
                }, Collectors.toList())));
    }

    private static List<Long> ids(List<QuestionMediaView> views) {
        return views.stream().map(QuestionMediaView::assetId).toList();
    }
}
