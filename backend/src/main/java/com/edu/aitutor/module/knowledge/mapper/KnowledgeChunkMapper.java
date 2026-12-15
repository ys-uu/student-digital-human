package com.edu.aitutor.module.knowledge.mapper;

import com.edu.aitutor.module.knowledge.entity.KnowledgeChunk;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 知识切片 Mapper。
 */
@Mapper
public interface KnowledgeChunkMapper {

    /** 逻辑删除某文档全部有效切片（回调落库前 / 文档删除时） */
    @Update("update knowledge_chunk set is_deleted = 1, update_time = now() " +
            "where document_id = #{documentId} and is_deleted = 0")
    int softDeleteByDocument(@Param("documentId") Long documentId);

    /** 批量写入切片 */
    @Insert("<script>" +
            "insert into knowledge_chunk (document_id, course_id, chunk_index, content, content_summary, " +
            "source_page, token_count, vector_id) values " +
            "<foreach collection='list' item='c' separator=','>" +
            "(#{c.documentId}, #{c.courseId}, #{c.chunkIndex}, #{c.content}, #{c.contentSummary}, " +
            "#{c.sourcePage}, #{c.tokenCount}, #{c.vectorId})" +
            "</foreach>" +
            "</script>")
    int insertBatch(@Param("list") List<KnowledgeChunk> chunks);

    @Select("select count(*) from knowledge_chunk where document_id = #{documentId} and is_deleted = 0")
    long countActiveByDocument(@Param("documentId") Long documentId);

    @Select("select id, document_id, course_id, chunk_index, content, content_summary, source_page, " +
            "token_count, vector_id, create_time, update_time, is_deleted " +
            "from knowledge_chunk where document_id = #{documentId} and is_deleted = 0 order by chunk_index")
    List<KnowledgeChunk> selectActiveByDocument(@Param("documentId") Long documentId);
}
