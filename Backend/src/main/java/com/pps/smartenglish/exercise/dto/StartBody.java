package com.pps.smartenglish.exercise.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.List;

/**
 * Body tùy chọn khi bắt đầu lượt: courseId (D-187) và partIds (D-210). Body của client cũ, kể cả hỏng, bị bỏ qua; trường có mặt
 * mà sai kiểu thì 400. partIds null = làm cả bài.
 */
public record StartBody(Long courseId, List<Long> partIds) {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_PARTS = 50;

    public static final StartBody NONE = new StartBody(null, null);

    public static StartBody parse(String body) {
        JsonNode root;
        try {
            root = body == null || body.isBlank() ? null : JSON.readTree(body);
        } catch (Exception e) {
            return NONE;
        }
        if (root == null) {
            return NONE;
        }
        return new StartBody(courseId(root.get("courseId")), partIds(root.get("partIds")));
    }

    private static Long courseId(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (!node.canConvertToLong() || !node.isIntegralNumber()) throw ApiException.validation("courseId", "Mã khóa học không hợp lệ");
        return node.asLong();
    }

    private static List<Long> partIds(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (!node.isArray() || node.isEmpty() || node.size() > MAX_PARTS) {
            throw ApiException.validation("partIds", "Cần danh sách từ 1 đến " + MAX_PARTS + " mã phần");
        }
        List<Long> ids = new ArrayList<>();
        for (JsonNode n : node) {
            if (!n.isIntegralNumber() || !n.canConvertToLong()) throw ApiException.validation("partIds", "Mã phần không hợp lệ");
            ids.add(n.asLong());
        }
        return ids;
    }
}
