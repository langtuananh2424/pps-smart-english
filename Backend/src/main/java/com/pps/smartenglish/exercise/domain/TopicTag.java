package com.pps.smartenglish.exercise.domain;

public enum TopicTag {
    CONNECTIVE("Từ nối"),
    GRAMMAR("Ngữ pháp");

    private final String label;

    TopicTag(String label) {
        this.label = label;
    }

    public String label() { return label; }
}
