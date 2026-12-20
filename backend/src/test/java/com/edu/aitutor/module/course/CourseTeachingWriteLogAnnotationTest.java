package com.edu.aitutor.module.course;

import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.studyplan.controller.PlanTaskController;
import com.edu.aitutor.module.studyplan.controller.StudyPlanController;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 课程与学习任务写接口日志接入自检：写接口必须声明 @OperationLog 且不能豁免业务日志校验。
 */
class CourseTeachingWriteLogAnnotationTest {

    private static final Class<?>[] CONTROLLERS = {
            CourseController.class,
            StudyPlanController.class,
            PlanTaskController.class
    };

    private static final Map<String, String> EXPECTED_TITLES = Map.ofEntries(
            Map.entry("CourseController#closePublishedCourseSearchCursor", "关闭课程搜索游标"),
            Map.entry("CourseController#react", "更新课程互动状态"),
            Map.entry("CourseController#create", "创建自建课程"),
            Map.entry("CourseController#createCustomClass", "创建教学班"),
            Map.entry("CourseController#updateCustomCourse", "编辑自建课程"),
            Map.entry("CourseController#setPublication", "更新课程发布状态"),
            Map.entry("StudyPlanController#create", "创建学习计划"),
            Map.entry("StudyPlanController#deletePlan", "删除学习计划"),
            Map.entry("StudyPlanController#publish", "发布学习计划"),
            Map.entry("StudyPlanController#publishToClass", "按班级发布学习任务"),
            Map.entry("PlanTaskController#finish", "完成学习任务")
    );

    @Test
    void allWriteEndpointsDeclareOperationLogWithoutExemption() {
        int writeCount = 0;
        for (Class<?> controller : CONTROLLERS) {
            for (Method method : controller.getDeclaredMethods()) {
                if (!isWrite(method)) {
                    continue;
                }
                writeCount++;
                OperationLog log = method.getAnnotation(OperationLog.class);
                String key = controller.getSimpleName() + "#" + method.getName();
                assertThat(log).as("%s 缺少 @OperationLog", key).isNotNull();
                assertThat(log.requireBizLog()).as("%s 不允许豁免业务日志校验", key).isTrue();
                assertThat(log.title()).as("%s 操作标题", key).isEqualTo(EXPECTED_TITLES.get(key));
            }
        }
        assertThat(writeCount).isEqualTo(EXPECTED_TITLES.size());
    }

    @Test
    void editCustomCourseKeepsAuditParam() {
        OperationLog log = findWriteMethod(CourseController.class, "updateCustomCourse")
                .getAnnotation(OperationLog.class);
        assertThat(log.saveParam()).isTrue();
    }

    private static Method findWriteMethod(Class<?> controller, String name) {
        for (Method method : controller.getDeclaredMethods()) {
            if (method.getName().equals(name) && isWrite(method)) {
                return method;
            }
        }
        throw new AssertionError("未找到写接口方法 " + controller.getSimpleName() + "#" + name);
    }

    private static boolean isWrite(Method method) {
        return method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class);
    }
}
