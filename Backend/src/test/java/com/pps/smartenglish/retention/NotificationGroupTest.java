package com.pps.smartenglish.retention;

import static com.pps.smartenglish.retention.domain.Notification.Type.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.retention.domain.Notification.Type;
import com.pps.smartenglish.retention.domain.NotificationGroup;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class NotificationGroupTest {

    @Test
    void everyTypeBelongsToExactlyItsExpectedGroup() {
        Map<NotificationGroup, Set<Type>> expected = Map.of(
                NotificationGroup.REMINDERS, Set.of(STREAK_REMINDER, ASSIGNMENT_NEW, ASSIGNMENT_DUE),
                NotificationGroup.GRADING, Set.of(WRITING_GRADED, EXERCISE_GRADED, ASSIGNMENT_GRADED),
                NotificationGroup.CLASS, Set.of(CLASS_ASSIGNED, CLASS_TRANSFERRED, SESSION_CHANGED, SESSION_REMINDER),
                NotificationGroup.SUPPORT, Set.of(TICKET_REPLY));

        var actual = Arrays.stream(Type.values())
                .collect(Collectors.groupingBy(NotificationGroup::of, Collectors.toSet()));
        assertEquals(expected, actual);
        assertEquals(NotificationGroup.values().length, actual.size());
    }
}
