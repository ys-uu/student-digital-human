package com.edu.aitutor.module.knowledge.mapper;

import com.edu.aitutor.module.knowledge.entity.KnowledgeDocument;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 知识库文档 Mapper。
 */
@Mapper
public interface KnowledgeDocumentMapper {

    String COLUMNS = "id, course_id, chapter_id, kb_id, doc_name, doc_type, file_url, file_id, file_type, " +
            "file_size, page_count, uploader_id, version_no, audit_status, ingest_status, ingest_error, " +
            "create_time, update_time, is_deleted";

    @Insert("insert into knowledge_document (course_id, chapter_id, kb_id, doc_name, doc_type, file_url, " +
            "file_id, file_type, file_size, uploader_id, version_no, audit_status, ingest_status, ingest_error) " +
            "values (#{courseId}, #{chapterId}, #{kbId}, #{docName}, #{docType}, #{fileUrl}, #{fileId}, " +
            "#{fileType}, #{fileSize}, #{uploaderId}, #{versionNo}, #{auditStatus}, #{ingestStatus}, #{ingestError})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(KnowledgeDocument doc);

    @Select("select " + COLUMNS + " from knowledge_document where id = #{id} and is_deleted = 0")
    KnowledgeDocument findById(@Param("id") Long id);

    /** 含逻辑删除记录，供回调幂等判断「文档已移除」 */
    @Select("select " + COLUMNS + " from knowledge_document where id = #{id}")
    KnowledgeDocument findAnyById(@Param("id") Long id);

    @Select("<script>" +
            "select " + COLUMNS + " from knowledge_document " +
            "where kb_id = #{kbId} and is_deleted = 0 " +
            "<if test='ingestStatus != null'> and ingest_status = #{ingestStatus} </if>" +
            "<if test='docType != null'> and doc_type = #{docType} </if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " and doc_name like concat('%', #{keyword}, '%') </if>" +
            " order by create_time desc, id desc limit #{offset}, #{size}" +
            "</script>")
    List<KnowledgeDocument> selectPage(@Param("kbId") Long kbId,
                                       @Param("ingestStatus") Integer ingestStatus,
                                       @Param("docType") Integer docType,
                                       @Param("keyword") String keyword,
                                       @Param("offset") int offset,
                                       @Param("size") int size);

    @Select("<script>" +
            "select count(*) from knowledge_document " +
            "where kb_id = #{kbId} and is_deleted = 0 " +
            "<if test='ingestStatus != null'> and ingest_status = #{ingestStatus} </if>" +
            "<if test='docType != null'> and doc_type = #{docType} </if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " and doc_name like concat('%', #{keyword}, '%') </if>" +
            "</script>")
    long countPage(@Param("kbId") Long kbId,
                   @Param("ingestStatus") Integer ingestStatus,
                   @Param("docType") Integer docType,
                   @Param("keyword") String keyword);

    @Select("select count(*) from knowledge_document where kb_id = #{kbId} and is_deleted = 0")
    long countActiveByKb(@Param("kbId") Long kbId);

    @Update("update knowledge_document set ingest_status = #{ingestStatus}, ingest_error = #{ingestError}, " +
            "update_time = now() where id = #{id} and is_deleted = 0")
    int updateIngestStatus(@Param("id") Long id,
                           @Param("ingestStatus") int ingestStatus,
                           @Param("ingestError") String ingestError);

    @Update("update knowledge_document set is_deleted = 1, update_time = now() where id = #{id} and is_deleted = 0")
    int logicalDelete(@Param("id") Long id);
}
