package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.dto.HomeworkForms.SharedCopy;
import com.edu.aitutor.module.homework.mapper.HomeworkQuestionMapper;
import com.edu.aitutor.module.homework.mapper.SharedQuestionMapper;
import com.edu.aitutor.module.homework.model.HomeworkData.GeneratedKey;
import com.edu.aitutor.module.homework.model.HomeworkData.Question;
import com.edu.aitutor.module.homework.model.QuestionBankScope;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import com.edu.aitutor.module.homework.vo.SharedQuestionViews;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Slf4j
@Service
@Transactional(readOnly = true)
public class HomeworkQuestionService {
    private final HomeworkQuestionMapper mapper;
    private final HomeworkAccess access;
    private final HomeworkViewAssembler views;
    private final ObjectMapper json;
    private final Validator validator;
    private final SharedQuestionMapper shared;

    public HomeworkQuestionService(HomeworkQuestionMapper mapper, HomeworkAccess access, HomeworkViewAssembler views,
                                   ObjectMapper json, Validator validator, SharedQuestionMapper shared) {
        this.mapper = mapper;
        this.access = access;
        this.views = views;
        this.json = json;
        this.validator = validator;
        this.shared = shared;
    }

    public PageResult<BankQuestion> list(long teacher, QuestionBankScope scope, int page, int size) {
        requireBank(teacher, scope, false);
        List<Question> rows = mapper.list(scope, size, (page - 1L) * size);
        Set<Long> locked = rows.isEmpty() ? Set.of()
                : new HashSet<>(mapper.referencedIds(rows.stream().map(Question::id).toList()));
        List<BankQuestion> items = rows.stream().map(q -> views.bank(q, true, locked.contains(q.id()))).toList();
        return new PageResult<>(mapper.count(scope), items);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void add(long teacher, QuestionBankScope scope, QuestionForm form) {
        requireBank(teacher, scope, true);
        var key = new GeneratedKey();
        mapper.insert(key, scope, teacher, form, check(scope, form));
        log.info("新增题目成功 questionId={} courseId={} customCourse={} teacherId={}", key.getId(), scope.id(), scope.customCourseId() != null, teacher);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void edit(long teacher, long questionId, QuestionForm form) {
        QuestionBankScope scope = editable(teacher, questionId);
        mapper.edit(questionId, form, check(scope, form));
        log.info("编辑题目成功 questionId={} courseId={} customCourse={} teacherId={}", questionId, scope.id(), scope.customCourseId() != null, teacher);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long teacher, long questionId) {
        QuestionBankScope scope = editable(teacher, questionId);
        mapper.remove(questionId);
        log.info("删除题目成功 questionId={} courseId={} customCourse={} teacherId={}", questionId, scope.id(), scope.customCourseId() != null, teacher);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ImportResult batch(long teacher, Import batch) {
        long course = batch.courseId();
        QuestionBankScope scope = QuestionBankScope.of(course, Boolean.TRUE.equals(batch.customCourse()));
        requireBank(teacher, scope, true);
        int totalCount = batch.questions().size();
        long start = System.nanoTime();
        log.info("开始批量导入题目 courseId={} customCourse={} teacherId={} totalCount={}",
                course, scope.customCourseId() != null, teacher, totalCount);
        List<ImportError> errors = new ArrayList<>();
        for (int index = 0; index < totalCount; index++) {
            QuestionForm form = batch.questions().get(index);
            try {
                mapper.insert(new GeneratedKey(), scope, teacher, form, check(scope, form));
            } catch (BusinessException exception) {
                int row = index + 1;
                errors.add(new ImportError(row, exception.getMessage()));
                log.debug("批量导入题目行被拒绝 courseId={} customCourse={} teacherId={} row={} reason=题目未通过校验",
                        course, scope.customCourseId() != null, teacher, row);
            }
        }
        int failureCount = errors.size();
        int successCount = totalCount - failureCount;
        log.info("批量导入题目完成 courseId={} customCourse={} teacherId={} totalCount={} successCount={} failureCount={} costMs={}",
                course, scope.customCourseId() != null, teacher, totalCount, successCount, failureCount,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        if (!errors.isEmpty()) {
            List<Integer> rejectedRows = errors.stream().limit(5).map(ImportError::row).toList();
            log.warn("批量导入题目含拒绝项 courseId={} customCourse={} teacherId={} failureCount={} rejectedRows={} reason={}",
                    course, scope.customCourseId() != null, teacher, failureCount, rejectedRows, "题目未通过校验");
        }
        return new ImportResult(successCount, failureCount, errors);
    }

    public List<SharedQuestionViews.Category> sharedCategories() {
        return shared.categories().stream().map(row -> new SharedQuestionViews.Category(row.categoryKey(), row.label())).toList();
    }

    public List<SharedQuestionViews.BankCourse> banks(long teacher) {
        return mapper.courses(teacher).stream().map(row -> new SharedQuestionViews.BankCourse(
                row.id(), row.courseName(), row.className(), row.customCourse())).toList();
    }

    public PageResult<SharedQuestionViews.Item> sharedQuestions(long teacher, QuestionBankScope scope, String category,
                                                              Integer type, String keyword, int page, int size) {
        requireBank(teacher, scope, false);
        String term = keyword == null || keyword.isBlank() ? null : keyword.strip();
        var rows = shared.list(scope, category, type, term, size, (page - 1L) * size).stream()
                .map(q -> new SharedQuestionViews.Item(id(q.id()), q.questionType(), q.difficulty(), q.content(),
                        views.options(q.id(), q.options()), q.answer(), q.analysis(), q.categoryKey(), q.categoryLabel(),
                        q.inCourse())).toList();
        return new PageResult<>(shared.count(category, type, term), rows);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SharedQuestionViews.CopyResult copyShared(long teacher, SharedCopy form) {
        long course = form.courseId();
        QuestionBankScope scope = QuestionBankScope.of(course, Boolean.TRUE.equals(form.customCourse()));
        requireBank(teacher, scope, true);
        long start = System.nanoTime();
        log.info("开始全科题库选题 courseId={} customCourse={} teacherId={} requestedCount={}",
                course, scope.customCourseId() != null, teacher, form.questionIds().size());
        var ids = form.questionIds().stream().distinct().toList();
        if (shared.available(ids) != ids.size()) throw notFound("部分题目已从全科题库移除，请刷新后重试");
        int copied = 0;
        for (long origin : ids) {
            if (shared.inCourse(scope, origin) > 0) continue;
            if (shared.copy(scope, origin) == 0) throw notFound("全科题库题目已移除，请刷新后重试");
            copied++;
        }
        int skipped = form.questionIds().size() - copied;
        log.info("全科题库选题完成 courseId={} customCourse={} teacherId={} requestedCount={} copied={} skipped={} costMs={}",
                course, scope.customCourseId() != null, teacher, form.questionIds().size(), copied, skipped,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        return new SharedQuestionViews.CopyResult(copied, skipped);
    }

    private void requireBank(long teacher, QuestionBankScope scope, boolean lock) {
        if (scope.courseId() != null) {
            access.course(scope.courseId(), teacher, lock);
            return;
        }
        Long custom = lock ? mapper.lockCustomCourse(scope.customCourseId(), teacher)
                : mapper.customCourse(scope.customCourseId(), teacher);
        if (custom == null) throw forbidden("只能管理自己的自建课程");
    }

    private QuestionBankScope editable(long teacher, long id) {
        QuestionBankScope scope = mapper.scope(id);
        if (scope == null) throw notFound("题目不存在");
        requireBank(teacher, scope, true);
        if (mapper.scope(id) == null) throw notFound("题目不存在");
        if (mapper.references(id) > 0) throw invalid("题目已用于作业，请新增一题保留原作答和评分");
        return scope;
    }

    private String check(QuestionBankScope scope, QuestionForm form) {
        if (form == null) throw invalid("题目不能为空");
        var violations = validator.validate(form);
        if (!violations.isEmpty()) {
            var error = violations.iterator().next();
            throw invalid(error.getPropertyPath() + " " + error.getMessage());
        }
        if (form.kpId() != null && (scope.courseId() == null || mapper.knowledgePoint(form.kpId(), scope.courseId()) == 0)) {
            throw invalid("知识点须属于本课程");
        }
        if (form.questionType() <= 4 && (form.answer() == null || form.answer().isBlank())) {
            throw invalid("客观题须填写标准答案");
        }
        if (form.questionType() <= 2) {
            Set<String> keys = letters(form.answer());
            if (form.options() == null || form.options().size() < 2 || keys.isEmpty()
                    || !form.options().keySet().containsAll(keys)
                    || form.questionType() == 1 && (keys.size() != 1 || form.answer().strip().length() != 1)) {
                throw invalid("选择题须至少有两个选项，标准答案须使用对应选项字母");
            }
        }
        if (form.questionType() == 3 && !Set.of("true", "false").contains(truth(form.answer()))) {
            throw invalid("判断题标准答案请填写「对」或「错」");
        }
        return form.options() == null ? null : json.writeValueAsString(form.options());
    }
}
