package com.edu.aitutor.module.studyplan.mapper;

import com.edu.aitutor.module.studyplan.dto.PlanViewData;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 学习计划 Mapper。
 */
@Mapper
public interface StudyPlanMapper {

    @Update("update study_plan set is_deleted = 1 " +
            "where id = #{planId} and user_id = #{userId} and is_deleted = 0")
    int softDeleteOwned(@Param("planId") Long planId, @Param("userId") Long userId);

    /** 新建计划，回填自增主键 */
    @Insert("insert into study_plan (user_id, course_id, custom_course_id, plan_type, title, source_type, " +
            "start_date, end_date, status, progress, item_count, finished_count) " +
            "values (#{userId}, #{courseId}, #{customCourseId}, #{planType}, #{title}, #{sourceType}, " +
            "#{startDate}, #{endDate}, #{status}, #{progress}, #{itemCount}, #{finishedCount})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(StudyPlan plan);

    /** 按主键查计划（未删除） */
    @Select("select * from study_plan where id = #{id} and is_deleted = 0")
    StudyPlan findById(@Param("id") Long id);

    /** 9.1 当前学生的计划列表（支持按课程/类型/状态过滤） */
    @Select("""
            select sp.id as planId, sp.course_id as courseId,
                   coalesce(cc.course_name, tcc.course_name) as courseName,
                   sp.plan_type as planType, sp.title, sp.source_type as sourceType,
                   sp.start_date as startDate, sp.end_date as endDate, sp.status, sp.progress,
                   sp.item_count as itemCount, sp.finished_count as finishedCount,
                   sp.create_time as createTime
            from study_plan sp
            left join course c on c.id = sp.course_id and c.is_deleted = 0
            left join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join teacher_custom_course tcc on tcc.id = sp.custom_course_id
            where sp.user_id = #{userId} and sp.is_deleted = 0
              and (#{courseId} is null or sp.course_id = #{courseId})
              and (#{planType} is null or sp.plan_type = #{planType})
              and (#{status} is null or sp.status = #{status})
            order by sp.create_time desc
            limit #{offset}, #{size}
            """)
    List<PlanViewData.PlanListItem> listByUser(@Param("userId") Long userId,
                                               @Param("courseId") Long courseId,
                                               @Param("planType") Integer planType,
                                               @Param("status") Integer status,
                                               @Param("offset") long offset,
                                               @Param("size") int size);

    @Select("""
            select count(*) from study_plan sp
            where sp.user_id = #{userId} and sp.is_deleted = 0
              and (#{courseId} is null or sp.course_id = #{courseId})
              and (#{planType} is null or sp.plan_type = #{planType})
              and (#{status} is null or sp.status = #{status})
            """)
    long countByUser(@Param("userId") Long userId, @Param("courseId") Long courseId,
                     @Param("planType") Integer planType, @Param("status") Integer status);

    /** 按主键 + 归属查计划（未删除），用于详情归属校验 */
    @Select("select * from study_plan where id = #{id} and user_id = #{userId} and is_deleted = 0")
    StudyPlan findByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    /** 回写计划进度与状态（任务完成时调用） */
    @Update("update study_plan set finished_count = #{finishedCount}, progress = #{progress}, " +
            "status = #{status}, update_time = now() where id = #{planId} and is_deleted = 0")
    int updateProgress(@Param("planId") Long planId, @Param("finishedCount") int finishedCount,
                       @Param("progress") int progress, @Param("status") int status);

    /** 查课程主档名称（计划详情展示用） */
    @Select("""
            select cc.course_name from course c
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            where c.id = #{courseId} and c.is_deleted = 0
            """)
    String selectCourseName(@Param("courseId") Long courseId);

    /** 查教师自建课名称（计划关联自建课时展示用） */
    @Select("select course_name from teacher_custom_course where id = #{customCourseId}")
    String selectCustomCourseName(@Param("customCourseId") Long customCourseId);
}
