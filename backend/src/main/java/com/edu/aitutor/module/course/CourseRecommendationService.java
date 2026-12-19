package com.edu.aitutor.module.course;

import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.module.course.CourseFeatureStore.Features;
import com.edu.aitutor.module.course.CourseFeatureStore.Item;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CourseRecommendationService {
    private static final int RESULTS = 6;
    private static final int RECALL_LIMIT = 18;
    private final CourseMapper courses;
    private final CourseFeatureStore featureStore;

    public CourseRecommendationService(CourseMapper courses, CourseFeatureStore featureStore) {
        this.courses = courses;
        this.featureStore = featureStore;
    }

    public List<PublishedCourse> recommend(long studentId, Integer subjectType) {
        Features features = featureStore.read(studentId);
        List<PublishedCourse> fresh = courses.recall(studentId, subjectType, null, null, false, RECALL_LIMIT);
        Map<String, PublishedCourse> candidates = new LinkedHashMap<>();
        fresh.forEach(course -> candidates.put(course.id(), course));

        List<String> hot = features.items().entrySet().stream()
                .filter(entry -> entry.getValue().heat() > 0
                        && (subjectType == null || entry.getValue().subjectType() == subjectType))
                .sorted(Comparator.<Map.Entry<String, Item>>comparingDouble(entry -> entry.getValue().heat()).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(RECALL_LIMIT)
                .map(Map.Entry::getKey)
                .toList();
        List<PublishedCourse> popular = hot.isEmpty()
                ? courses.recall(studentId, subjectType, null, null, true, RECALL_LIMIT)
                : courses.recall(studentId, subjectType, hot, null, false, RECALL_LIMIT);
        popular.forEach(course -> candidates.putIfAbsent(course.id(), course));

        if (subjectType == null && !features.subjects().isEmpty()) {
            List<Integer> preferred = features.subjects().entrySet().stream()
                    .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                    .limit(2).map(Map.Entry::getKey).toList();
            courses.recall(studentId, null, null, preferred, false, RECALL_LIMIT)
                    .forEach(course -> candidates.putIfAbsent(course.id(), course));
        }

        List<PublishedCourse> ranked = candidates.values().stream()
                .map(course -> course.withHeat(item(features, course).heat()))
                .sorted(Comparator.<PublishedCourse>comparingDouble(course -> score(course, features)).reversed()
                        .thenComparing(Comparator.comparingLong(PublishedCourse::selectedCount).reversed()))
                .toList();
        List<PublishedCourse> result = diversify(ranked, subjectType == null);
        if (result.size() == RESULTS) {
            fresh.stream().filter(course -> !course.selected() && item(features, course).impressions5m() == 0)
                    .findFirst().ifPresent(course -> {
                        if (result.stream().noneMatch(existing -> existing.id().equals(course.id()))) {
                            result.set(RESULTS - 1, course.withHeat(item(features, course).heat()));
                        }
                    });
        }
        return result;
    }

    private static List<PublishedCourse> diversify(List<PublishedCourse> ranked, boolean mixSubjects) {
        List<PublishedCourse> result = new ArrayList<>(RESULTS);
        List<PublishedCourse> deferred = new ArrayList<>();
        Map<Integer, Integer> subjectCounts = new HashMap<>();
        for (PublishedCourse course : ranked) {
            if (mixSubjects && subjectCounts.getOrDefault(course.subjectType(), 0) >= 2) {
                deferred.add(course);
                continue;
            }
            result.add(course);
            subjectCounts.merge(course.subjectType(), 1, Integer::sum);
            if (result.size() == RESULTS) return result;
        }
        result.addAll(deferred.subList(0, Math.min(deferred.size(), RESULTS - result.size())));
        return result;
    }

    private static double score(PublishedCourse course, Features features) {
        Item item = item(features, course);
        double momentum = Math.min(2, item.clicks5m() / (item.impressions5m() + 5.0) * 2);
        double interest = Math.min(6, features.subjects().getOrDefault(course.subjectType(), 0.0));
        return course.heat() + momentum + interest;
    }

    private static Item item(Features features, PublishedCourse course) {
        return features.items().getOrDefault(course.id(), Item.EMPTY);
    }
}
