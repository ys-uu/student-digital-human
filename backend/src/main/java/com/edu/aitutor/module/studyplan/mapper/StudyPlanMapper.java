package com.edu.aitutor.module.studyplan.mapper;

import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 学习计划 Mapper。
 */
@Mapper
public interface StudyPlanMapper {

    /** 新建计划，回填自增主键 */
    @Insert("insert into study_plan (user_id, course_id, plan_type, title, source_type, " +
            "start_date, end_date, status, progress, item_count, finished_count) " +
            "values (#{userId}, #{courseId}, #{planType}, #{title}, #{sourceType}, " +
            "#{startDate}, #{endDate}, #{status}, #{progress}, #{itemCount}, #{finishedCount})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(StudyPlan plan);

    /** 按主键查计划（未删除） */
    @Select("select * from study_plan where id = #{id} and is_deleted = 0")
    StudyPlan findById(@Param("id") Long id);
}
