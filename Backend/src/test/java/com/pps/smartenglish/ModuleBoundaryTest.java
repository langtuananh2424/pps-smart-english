package com.pps.smartenglish;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** SRS 6.1: chốt ranh giới module bằng cách quét mã nguồn. Danh sách tồn đọng chỉ được co lại. */
class ModuleBoundaryTest {

    private static final Path ROOT = Path.of("src/main/java/com/pps/smartenglish");

    /** "file -> module": file đang gọi repository của module đó. Không thêm mục mới. */
    private static final Set<String> REPOSITORY_BACKLOG = Set.of(
            "ai/service/AiQuotaHistoryService.java -> catalog",
            "ai/service/AiQuotaService.java -> catalog",
            "ai/service/AiQuotaService.java -> commerce",
            "catalog/service/CmsCourseService.java -> classroom",
            "catalog/service/CourseStatsService.java -> commerce",
            "classroom/service/AiAssignmentSubmissions.java -> ai",
            "classroom/service/AssignmentProgressService.java -> exercise",
            "classroom/service/AssignmentService.java -> exercise",
            "classroom/service/ClassBulkService.java -> commerce",
            "classroom/service/ClassMemberService.java -> commerce",
            "classroom/service/ClassService.java -> catalog",
            "classroom/service/EarlyUnlockService.java -> catalog",
            "classroom/service/LagThresholdService.java -> catalog",
            "classroom/service/PlacementEligibility.java -> commerce",
            "commerce/service/EmailVerification.java -> auth",
            "commerce/service/EntitlementGranter.java -> catalog",
            "commerce/service/ProductAdminService.java -> catalog",
            "exercise/listening/AudioMediaService.java -> media",
            "exercise/service/BankGate.java -> catalog",
            "exercise/service/CmsPracticeSetService.java -> catalog",
            "exercise/service/ExamService.java -> catalog",
            "exercise/service/ExtraOverviewService.java -> catalog",
            "exercise/service/ExtraStartService.java -> catalog",
            "exercise/service/PracticeSetService.java -> catalog",
            "lessoncontent/LessonGlossaryService.java -> catalog",
            "lessoncontent/LessonSubtitleService.java -> catalog",
            "lms/service/CourseProgressService.java -> catalog",
            "lms/service/UnitGateService.java -> catalog",
            "placement/service/CmsPlacementService.java -> exercise",
            "placement/service/CourseRecommender.java -> catalog",
            "placement/service/PlacementStartService.java -> exercise",
            "provision/service/ProvisionPlanner.java -> catalog",
            "provision/service/StudentProvisionService.java -> catalog",
            "retention/service/StatsService.java -> profile",
            "retention/service/StreakReminderService.java -> profile",
            "retention/service/StreakService.java -> profile",
            "retention/service/XpService.java -> profile",
            "suggestion/service/PlacementBandSource.java -> placement",
            "suggestion/service/SelfLevelBandSource.java -> profile",
            "support/service/SupportService.java -> auth"
    );

    /** Cặp module đang phụ thuộc hai chiều. Không thêm mục mới. */
    private static final Set<String> CYCLE_BACKLOG = Set.of(
            "auth <-> profile",
            "auth <-> shared",
            "catalog <-> classroom",
            "catalog <-> commerce",
            "catalog <-> lessoncontent",
            "catalog <-> media",
            "exercise <-> placement",
            "profile <-> suggestion"
    );

    // giữ nguyên chuỗi, chỉ bỏ comment: {@link} trong javadoc không phải phụ thuộc
    private static final Pattern COMMENT_OR_LITERAL = Pattern.compile(
            "(\"\"\"[\\s\\S]*?\"\"\"|\"[^\"\\\\\\n]*+(?:\\\\.[^\"\\\\\\n]*+)*+\"|'(?:\\\\.|[^'\\\\\\n])+')|//[^\\n]*+|/\\*[\\s\\S]*?\\*/");
    private static final Pattern REFERENCE = Pattern.compile("com\\.pps\\.smartenglish\\.([a-z]+)\\.([\\w.]+)");

    private record Source(String name, String module, String code) {}

    private static final List<Source> SOURCES = load();

    @Test
    void modulesDoNotUseOtherModulesRepositories() {
        Set<String> found = new TreeSet<>();
        for (var s : SOURCES) {
            var m = REFERENCE.matcher(s.code());
            while (m.find()) {
                if (!m.group(1).equals(s.module()) && ("." + m.group(2)).contains(".repository.")) {
                    found.add(s.name() + " -> " + m.group(1));
                }
            }
        }
        check(found, REPOSITORY_BACKLOG, "gọi repository của module khác; thêm interface đọc ở <module chủ>/api "
                + "(hoặc cổng ở <module gọi>/port) rồi inject qua constructor");
    }

    @Test
    void noNewCyclesBetweenModules() {
        Map<String, Set<String>> uses = new LinkedHashMap<>();
        Map<String, String> example = new LinkedHashMap<>();
        for (var s : SOURCES) {
            var m = REFERENCE.matcher(s.code());
            while (m.find()) {
                if (!m.group(1).equals(s.module())) {
                    uses.computeIfAbsent(s.module(), k -> new TreeSet<>()).add(m.group(1));
                    example.putIfAbsent(s.module() + ">" + m.group(1), s.name());
                }
            }
        }
        Set<String> found = new TreeSet<>();
        uses.forEach((from, tos) -> tos.forEach(to -> {
            if (from.compareTo(to) < 0 && uses.getOrDefault(to, Set.of()).contains(from)) {
                found.add(from + " <-> " + to);
            }
        }));
        var where = new ArrayList<String>();
        for (var pair : found) {
            if (!CYCLE_BACKLOG.contains(pair)) {
                var p = pair.split(" <-> ");
                where.add(example.get(p[0] + ">" + p[1]) + " và " + example.get(p[1] + ">" + p[0]));
            }
        }
        check(found, CYCLE_BACKLOG, "phụ thuộc hai chiều; đảo một chiều bằng cổng ở <module gọi>/port. Ví dụ: " + where);
    }

    @Test
    void homeDoesNotTouchOtherModulesEntities() {
        var entity = Pattern.compile("@Entity\\b[\\s\\S]*?\\bclass\\s+(\\w+)");
        Map<String, String> entities = new LinkedHashMap<>();
        for (var s : SOURCES) {
            var m = entity.matcher(s.code());
            if (!s.module().equals("home") && m.find()) {
                // FQN để record cùng tên trong <module>/api không bị tính là entity
                entities.put("com.pps.smartenglish." + s.name().replace(".java", "").replace('/', '.'), m.group(1));
            }
        }
        assertTrue(entities.size() > 10, "không quét ra entity nào, kiểm tra lại mẫu");
        // tên entity trong JPQL không có import nên phải soi riêng phần thân @Query
        var query = Pattern.compile("@Query\\s*\\((\"\"\"[\\s\\S]*?\"\"\"|[^)]*(?:\\)[^\\n]*)?)");
        List<String> bad = new ArrayList<>();
        for (var s : SOURCES) {
            if (!s.module().equals("home")) {
                continue;
            }
            var queries = new StringBuilder();
            var q = query.matcher(s.code());
            while (q.find()) {
                queries.append(q.group(1)).append('\n');
            }
            entities.forEach((fqn, name) -> {
                String wildcard = fqn.substring(0, fqn.lastIndexOf('.')) + ".*";
                boolean imported = Pattern.compile(Pattern.quote(fqn) + "\\b").matcher(s.code()).find()
                        || s.code().contains(wildcard);
                if (imported || Pattern.compile("\\b" + name + "\\b").matcher(queries).find()) {
                    bad.add(s.name() + " dùng entity " + fqn);
                }
            });
        }
        assertTrue(bad.isEmpty(), () -> "home chỉ được đọc qua interface <module>/api:\n" + String.join("\n", bad));
    }

    private static void check(Set<String> found, Set<String> backlog, String fix) {
        Set<String> added = new TreeSet<>(found);
        added.removeAll(backlog);
        Set<String> stale = new TreeSet<>(backlog);
        stale.removeAll(new HashSet<>(found));
        assertTrue(added.isEmpty(), () -> "Vi phạm mới (" + fix + "):\n" + String.join("\n", added));
        assertTrue(stale.isEmpty(), () -> "Đã hết vi phạm, xóa khỏi danh sách tồn đọng:\n" + String.join("\n", stale));
    }

    private static List<Source> load() {
        try (var files = Files.walk(ROOT)) {
            return files.filter(f -> f.toString().endsWith(".java") && ROOT.relativize(f).getNameCount() > 1).sorted()
                    .map(ModuleBoundaryTest::read).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Source read(Path file) {
        try {
            var relative = ROOT.relativize(file);
            var code = COMMENT_OR_LITERAL.matcher(Files.readString(file))
                    .replaceAll(m -> m.group(1) == null ? " " : java.util.regex.Matcher.quoteReplacement(m.group(1)));
            return new Source(relative.toString().replace('\\', '/'), relative.getName(0).toString(), code);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
