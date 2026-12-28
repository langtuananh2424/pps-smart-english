package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.BankPackage.GroupItem;
import com.pps.smartenglish.exercise.dto.BankPackage.Image;
import com.pps.smartenglish.exercise.dto.BankPackage.MediaItem;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * D-252: ô media ghi tên file hoặc đường dẫn tương đối (audio/part1.mp3) thay cho mã M{id}. Giao diện tải file lên thư viện rồi gửi
 * bảng "chữ trong ô -> id"; lớp này đổi thành mã để các bước sau không phân biệt. File chưa có trong bảng nằm ở missing().
 */
final class MediaFiles {

    private static final Pattern FILE = Pattern.compile("(?!.*://).+\\.[A-Za-z0-9]{2,5}");

    private final Map<String, Long> ids;
    private final Set<String> missing = new LinkedHashSet<>();

    MediaFiles(Map<String, Long> ids) {
        this.ids = ids == null ? Map.of() : ids;
    }

    static boolean isFile(String ref) {
        return ref != null && FILE.matcher(ref.strip()).matches();
    }

    List<String> missing() {
        return List.copyOf(missing);
    }

    BankPackage resolve(BankPackage pkg) {
        return new BankPackage(pkg.format(), groups(pkg.partList()), groups(pkg.groupList()),
                pkg.questionList().stream().map(this::question).toList());
    }

    private List<GroupItem> groups(List<GroupItem> list) {
        return list.stream().map(g -> g == null ? null : new GroupItem(g.key(), g.part(), g.title(), g.instruction(), g.passageHtml(),
                g.transcriptHtml(), code(g.audio()), code(g.video()), g.youtube(), g.videoDurationSec(), g.layout(), g.playLimit(),
                g.sortOrder(), g.origin())).toList();
    }

    private QuestionItem question(QuestionItem q) {
        if (q == null) {
            return null;
        }
        List<ChoiceItem> choices = q.choices() == null ? null : q.choices().stream().map(this::choice).toList();
        List<MediaItem> media = q.media() == null ? null : q.media().stream()
                .map(m -> m == null ? null : new MediaItem(code(m.media()), m.role(), m.size(), m.alt())).toList();
        return new QuestionItem(q.key(), q.group(), q.type(), q.variant(), q.sortOrder(), q.prompt(), q.promptHtml(), choices, q.payload(),
                q.answerKey(), q.explanation(), q.tags(), q.topicTags(), q.skill(), q.instruction(), q.transcriptExcerpt(), media, q.origin());
    }

    private ChoiceItem choice(ChoiceItem c) {
        if (c == null || c.image() == null) {
            return c;
        }
        Image i = c.image();
        return new ChoiceItem(c.label(), c.content(), c.contentHtml(), new Image(code(i.media()), i.alt(), i.size(), i.pos()), c.isCorrect(),
                c.explanation());
    }

    private String code(String ref) {
        if (!isFile(ref)) {
            return ref;
        }
        Long id = ids.get(ref.strip());
        if (id == null) {
            missing.add(ref.strip());
            return ref;
        }
        return "M" + id;
    }
}
