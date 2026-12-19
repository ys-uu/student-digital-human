package com.edu.aitutor.module.courseguide;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 知识点维护 Mapper（14.5 / 14.6）。
 *
 * <p>支持两类课程归属：开课记录（course.id）与教师自建课（teacher_custom_course.id），
 * 由入参 courseId / customCourseId 二选一确定范围，另一个传 null。</p>
 */
@Mapper
public interface KnowledgePointAdminMapper {

    /** 课程下拉：教务看全部，教师只看自己任课课程；同时包含自建课（customCourse=true） */
    @Select("""
            <script>
            select * from (
              select c.id as courseId, cc.course_name as courseName, ci.class_name as className,
                     u.real_name as teacherName, c.teacher_id as teacherId, 0 as customCourse
              from course c
              join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
              left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
              left join sys_user u on u.id = c.teacher_id and u.is_deleted = 0
              where c.is_deleted = 0
                <if test='teacherId != null'> and c.teacher_id = #{teacherId} </if>
                <if test='keyword != null and keyword != ""'>
                  and (locate(#{keyword}, cc.course_name) > 0 or locate(#{keyword}, ci.class_name) > 0)
                </if>
              union all
              select tc.id, tc.course_name, null, u.real_name, tc.teacher_id, 1
              from teacher_custom_course tc
              left join sys_user u on u.id = tc.teacher_id and u.is_deleted = 0
              where 1 = 1
                <if test='teacherId != null'> and tc.teacher_id = #{teacherId} </if>
                <if test='keyword != null and keyword != ""'>
                  and locate(#{keyword}, tc.course_name) > 0
                </if>
            ) t
            order by t.customCourse, t.courseId desc
            limit 200
            </script>
            """)
    List<CourseOption> listCourses(@Param("teacherId") Long teacherId,
                                   @Param("keyword") String keyword);

    /** 开课记录归属教师，用于越权校验；课程不存在返回 null */
    @Select("select teacher_id from course where id = #{courseId} and is_deleted = 0")
    Long findCourseTeacher(@Param("courseId") long courseId);

    /** 自建课归属教师，用于越权校验；自建课不存在返回 null */
    @Select("select teacher_id from teacher_custom_course where id = #{customCourseId}")
    Long findCustomCourseTeacher(@Param("customCourseId") long customCourseId);

    /** 章节下拉（导入时选择目标章节），按开课记录或自建课范围查询 */
    @Select("""
            <script>
            select id as chapterId, chapter_no as chapterNo, chapter_name as chapterName
            from chapter
            where is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            order by sort_order, chapter_no
            </script>
            """)
    List<ChapterOption> listChapters(@Param("courseId") Long courseId,
                                     @Param("customCourseId") Long customCourseId);

    /** 按章节号定位章节，找不到返回 null */
    @Select("""
            <script>
            select id from chapter
            where chapter_no = #{chapterNo} and is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            limit 1
            </script>
            """)
    Long findChapterByNo(@Param("courseId") Long courseId,
                         @Param("customCourseId") Long customCourseId,
                         @Param("chapterNo") String chapterNo);

    /** 同课程下章节号是否已存在 */
    @Select("""
            <script>
            select count(*) from chapter
            where chapter_no = #{chapterNo} and is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            </script>
            """)
    int countChapterNo(@Param("courseId") Long courseId,
                       @Param("customCourseId") Long customCourseId,
                       @Param("chapterNo") String chapterNo);

    /** 当前课程已有章节的最大排序号 */
    @Select("""
            <script>
            select coalesce(max(sort_order), 0) from chapter
            where is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            </script>
            """)
    int maxChapterSort(@Param("courseId") Long courseId,
                       @Param("customCourseId") Long customCourseId);

    /** 新增章节（自建课没有章节时用于建章后再导入知识点） */
    @Insert("""
            insert into chapter (course_id, custom_course_id, chapter_no, chapter_name, parent_id, sort_order)
            values (#{courseId}, #{customCourseId}, #{chapterNo}, #{chapterName}, 0, #{sortOrder})
            """)
    int insertChapter(@Param("courseId") Long courseId,
                      @Param("customCourseId") Long customCourseId,
                      @Param("chapterNo") String chapterNo,
                      @Param("chapterName") String chapterName,
                      @Param("sortOrder") int sortOrder);

    /** 同课程同章节下是否已存在同名知识点 */
    @Select("""
            <script>
            select count(*) from knowledge_point
            where chapter_id = #{chapterId} and kp_name = #{kpName} and is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            </script>
            """)
    int countSameName(@Param("courseId") Long courseId,
                      @Param("customCourseId") Long customCourseId,
                      @Param("chapterId") long chapterId,
                      @Param("kpName") String kpName);

    /** 当前章节已有知识点的最大排序号，用于追加导入时保持顺序 */
    @Select("""
            <script>
            select coalesce(max(sort_order), 0) from knowledge_point
            where chapter_id = #{chapterId} and is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            </script>
            """)
    int maxSortOrder(@Param("courseId") Long courseId,
                     @Param("customCourseId") Long customCourseId,
                     @Param("chapterId") long chapterId);

    @Insert("""
            insert into knowledge_point
              (course_id, custom_course_id, chapter_id, kp_code, kp_name, is_key, is_hard, is_exam_point, is_error_prone,
               importance, mastery_threshold, sort_order)
            values
              (#{courseId}, #{customCourseId}, #{chapterId}, #{kpCode}, #{kpName}, #{isKey}, #{isHard}, #{isExamPoint},
               #{isErrorProne}, #{importance}, #{masteryThreshold}, #{sortOrder})
            """)
    int insertKnowledgePoint(@Param("courseId") Long courseId,
                             @Param("customCourseId") Long customCourseId,
                             @Param("chapterId") long chapterId,
                             @Param("kpCode") String kpCode,
                             @Param("kpName") String kpName,
                             @Param("isKey") int isKey,
                             @Param("isHard") int isHard,
                             @Param("isExamPoint") int isExamPoint,
                             @Param("isErrorProne") int isErrorProne,
                             @Param("importance") int importance,
                             @Param("masteryThreshold") int masteryThreshold,
                             @Param("sortOrder") int sortOrder);

    /** 课程下的知识点列表（14.6 标签维护），带章节号与章节名，可按章节与关键词筛选 */
    @Select("""
            <script>
            select kp.id, kp.chapter_id as chapterId, ch.chapter_no as chapterNo, ch.chapter_name as chapterName,
                   kp.kp_code as kpCode, kp.kp_name as kpName,
                   kp.is_key as isKey, kp.is_hard as isHard, kp.is_exam_point as isExamPoint,
                   kp.is_error_prone as isErrorProne, kp.importance,
                   kp.mastery_threshold as masteryThreshold, kp.sort_order as sortOrder
            from knowledge_point kp
            left join chapter ch on ch.id = kp.chapter_id and ch.is_deleted = 0
            where kp.is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and kp.custom_course_id = #{customCourseId} and kp.course_id is null</when>
              <otherwise> and kp.course_id = #{courseId} and kp.custom_course_id is null</otherwise>
            </choose>
              <if test='chapterId != null'> and kp.chapter_id = #{chapterId} </if>
              <if test='keyword != null and keyword != ""'>
                and (locate(#{keyword}, kp.kp_name) > 0 or locate(#{keyword}, kp.kp_code) > 0)
              </if>
            order by ch.sort_order, kp.sort_order, kp.id
            limit 2000
            </script>
            """)
    List<KnowledgePointRow> listKnowledgePoints(@Param("courseId") Long courseId,
                                                @Param("customCourseId") Long customCourseId,
                                                @Param("chapterId") Long chapterId,
                                                @Param("keyword") String keyword);

    /** 知识点所属课程范围，用于标签调整时的越权校验；不存在返回 null */
    @Select("""
            select course_id as courseId, custom_course_id as customCourseId
            from knowledge_point where id = #{kpId} and is_deleted = 0
            """)
    KnowledgePointScope findKnowledgePointScope(@Param("kpId") long kpId);

    /** 调整知识点标签与重要度，入参为 null 的字段保持不变（PATCH 语义） */
    @Update("""
            <script>
            update knowledge_point
            <set>
              <if test='isKey != null'>is_key = #{isKey},</if>
              <if test='isHard != null'>is_hard = #{isHard},</if>
              <if test='isExamPoint != null'>is_exam_point = #{isExamPoint},</if>
              <if test='isErrorProne != null'>is_error_prone = #{isErrorProne},</if>
              <if test='importance != null'>importance = #{importance},</if>
              update_time = now()
            </set>
            where id = #{kpId} and is_deleted = 0
            </script>
            """)
    int updateTags(@Param("kpId") long kpId,
                   @Param("isKey") Integer isKey,
                   @Param("isHard") Integer isHard,
                   @Param("isExamPoint") Integer isExamPoint,
                   @Param("isErrorProne") Integer isErrorProne,
                   @Param("importance") Integer importance);

    /** 按主键校验章节是否属于当前课程 */
    @Select("""
            <script>
            select id from chapter where id = #{chapterId} and is_deleted = 0
            <choose>
              <when test='customCourseId != null'> and custom_course_id = #{customCourseId} and course_id is null</when>
              <otherwise> and course_id = #{courseId} and custom_course_id is null</otherwise>
            </choose>
            </script>
            """)
    Long findChapterId(@Param("courseId") Long courseId,
                       @Param("customCourseId") Long customCourseId,
                       @Param("chapterId") long chapterId);

    record CourseOption(long courseId, String courseName, String className, String teacherName,
                        Long teacherId, boolean customCourse) {
    }

    record ChapterOption(long chapterId, String chapterNo, String chapterName) {
    }

    record KnowledgePointRow(long id, long chapterId, String chapterNo, String chapterName,
                             String kpCode, String kpName, Boolean isKey, Boolean isHard,
                             Boolean isExamPoint, Boolean isErrorProne, Integer importance,
                             Integer masteryThreshold, Integer sortOrder) {
    }

    record KnowledgePointScope(Long courseId, Long customCourseId) {
    }
}
