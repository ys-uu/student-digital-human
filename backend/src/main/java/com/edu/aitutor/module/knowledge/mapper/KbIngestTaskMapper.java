package com.edu.aitutor.module.knowledge.mapper;

import com.edu.aitutor.module.knowledge.entity.KbIngestTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 入库任务 Mapper（kb_ingest_task，v2.7 增量脚本）。
 */
@Mapper
public interface KbIngestTaskMapper {

    String COLUMNS = "id, task_no, document_id, kb_id, user_id, status, progress, msg, create_time, update_time";

    @Insert("insert into kb_ingest_task (task_no, document_id, kb_id, user_id, status, progress, msg) " +
            "values (#{taskNo}, #{documentId}, #{kbId}, #{userId}, #{status}, #{progress}, #{msg})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(KbIngestTask task);

    @Select("select " + COLUMNS + " from kb_ingest_task where task_no = #{taskNo}")
    KbIngestTask findByTaskNo(@Param("taskNo") String taskNo);

    @Select("select " + COLUMNS + " from kb_ingest_task where document_id = #{documentId} " +
            "order by id desc limit 1")
    KbIngestTask findLatestByDocument(@Param("documentId") Long documentId);

    /** 该文档仍在待处理/处理中的任务（用于重复触发幂等） */
    @Select("select " + COLUMNS + " from kb_ingest_task where document_id = #{documentId} " +
            "and status in (0, 1) order by id desc limit 1")
    KbIngestTask findActiveByDocument(@Param("documentId") Long documentId);

    @Update("update kb_ingest_task set status = #{status}, progress = #{progress}, msg = #{msg}, " +
            "update_time = now() where id = #{id}")
    int updateStatus(@Param("id") Long id,
                     @Param("status") int status,
                     @Param("progress") int progress,
                     @Param("msg") String msg);
}
