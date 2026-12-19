package com.edu.aitutor.module.course;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashSet;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "aitutor.course-search.sync-mode", havingValue = "canal")
public class CourseSearchCanalConsumer {
    private static final String LISTENER_ID = "course-search-canal";

    private final CourseMapper courses;
    private final CourseSearchService search;
    private final ObjectMapper json;
    private final KafkaListenerEndpointRegistry listeners;

    public CourseSearchCanalConsumer(CourseMapper courses, CourseSearchService search, ObjectMapper json,
                                     KafkaListenerEndpointRegistry listeners) {
        this.courses = courses;
        this.search = search;
        this.json = json;
        this.listeners = listeners;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startAfterBackfill() {
        search.prepareCanalConsumer();
        var listener = listeners.getListenerContainer(LISTENER_ID);
        if (listener == null) throw new IllegalStateException("Course search Canal listener was not registered");
        listener.start();
    }

    @KafkaListener(id = LISTENER_ID, topics = "${aitutor.course-search.kafka.topic:course.search.changes}",
            groupId = "${aitutor.course-search.kafka.group-id:course-search-sync}",
            containerFactory = "courseSearchKafkaListenerContainerFactory", autoStartup = "false")
    public void onMessage(String payload) {
        try {
            JsonNode root = json.readTree(payload);
            Set<Long> courseIds = new LinkedHashSet<>();
            Set<Long> teacherIds = new LinkedHashSet<>();
            collectChanges(root, courseIds, teacherIds);
            for (long teacherId : teacherIds) courseIds.addAll(courses.courseIdsForTeacher(teacherId));
            for (long courseId : courseIds) search.synchronizeFromMysql(courseId);
        } catch (JacksonException error) {
            throw new IllegalArgumentException("Invalid Canal course change message", error);
        }
    }

    private void collectChanges(JsonNode node, Set<Long> courseIds, Set<Long> teacherIds) {
        if (node.isArray()) {
            for (JsonNode child : node) collectChanges(child, courseIds, teacherIds);
            return;
        }
        JsonNode entries = node.path("entries");
        if (entries.isArray()) {
            collectChanges(entries, courseIds, teacherIds);
            return;
        }
        if (node.path("isDdl").asBoolean(false)) return;
        String table = node.path("table").asString("");
        if (!"teacher_custom_course".equals(table) && !"sys_user".equals(table)) return;

        JsonNode rows = node.path("data");
        JsonNode oldRows = node.path("old");
        boolean update = "UPDATE".equalsIgnoreCase(node.path("type").asString(""));
        if (rows.isArray()) {
            for (int i = 0; i < rows.size(); i++) {
                JsonNode old = oldRows.isArray() && i < oldRows.size() ? oldRows.get(i) : null;
                addAffectedId(table, rows.get(i), old, update, courseIds, teacherIds);
            }
        } else if (rows.isObject()) {
            addAffectedId(table, rows, oldRows, update, courseIds, teacherIds);
        } else {
            throw new IllegalArgumentException("Canal row event has no data for table " + table);
        }
    }

    private void addAffectedId(String table, JsonNode row, JsonNode old, boolean update,
                               Set<Long> courseIds, Set<Long> teacherIds) {
        if ("sys_user".equals(table) && update && old != null && old.isObject()
                && !old.has("real_name") && !old.has("status") && !old.has("is_deleted")) return;
        JsonNode id = row.path("id");
        if (!id.isNumber() && !id.isString()) {
            throw new IllegalArgumentException("Canal row event has no id for table " + table);
        }
        long value = id.isNumber() ? id.asLong() : parseId(id.asString(), table);
        if (value <= 0) throw new IllegalArgumentException("Canal row event has an invalid id for table " + table);
        if ("teacher_custom_course".equals(table)) courseIds.add(value);
        else teacherIds.add(value);
    }

    private long parseId(String value, String table) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Canal row event has an invalid id for table " + table, error);
        }
    }
}
