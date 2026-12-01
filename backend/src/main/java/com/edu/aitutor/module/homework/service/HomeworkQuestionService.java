package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.mapper.HomeworkQuestionMapper;
import com.edu.aitutor.module.homework.model.HomeworkData.Question;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.edu.aitutor.module.homework.service.HomeworkRules.*;

@Service
@Transactional(readOnly = true)
public class HomeworkQuestionService {
    private final HomeworkQuestionMapper mapper;
    private final HomeworkAccess access;
    private final HomeworkViewAssembler views;
    private final ObjectMapper json;
    private final Validator validator;

    public HomeworkQuestionService(HomeworkQuestionMapper mapper, HomeworkAccess access, HomeworkViewAssembler views,
                                   ObjectMapper json, Validator validator) {
        this.mapper = mapper;
        this.access = access;
        this.views = views;
        this.json = json;
        this.validator = validator;
    }

    public PageResult<BankQuestion> list(long teacher, long course, int page, int size) {
        access.course(course, teacher, false);
        List<Question> rows = mapper.list(course, size, (page - 1L) * size);
        Set<Long> locked = rows.isEmpty() ? Set.of()
                : new HashSet<>(mapper.referencedIds(rows.stream().map(Question::id).toList()));
        List<BankQuestion> items = rows.stream().map(q -> views.bank(q, true, locked.contains(q.id()))).toList();
        return new PageResult<>(mapper.count(course), items);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void add(long teacher, long course, QuestionForm form) {
        access.course(course, teacher, true);
        mapper.insert(course, form, check(course, form));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void edit(long teacher, long questionId, QuestionForm form) {
        Question row = editable(teacher, questionId);
        mapper.edit(questionId, form, check(row.courseId(), form));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long teacher, long questionId) {
        editable(teacher, questionId);
        mapper.remove(questionId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ImportResult batch(long teacher, Import batch) {
        long course = batch.courseId();
        access.course(course, teacher, true);
        List<ImportError> errors = new ArrayList<>();
        for (int index = 0; index < batch.questions().size(); index++) {
            QuestionForm form = batch.questions().get(index);
            try {
                mapper.insert(course, form, check(course, form));
            } catch (BusinessException exception) {
                errors.add(new ImportError(index + 1, exception.getMessage()));
            }
        }
        return new ImportResult(batch.questions().size() - errors.size(), errors.size(), errors);
    }

    private Question editable(long teacher, long id) {
        Question question = mapper.question(id);
        if (question == null) throw notFound("题目不存在");
        access.course(question.courseId(), teacher, true);
        question = mapper.question(id);
        if (question == null) throw notFound("题目不存在");
        if (mapper.references(id) > 0) throw invalid("题目已用于作业，请新增一题保留原作答和评分");
        return question;
    }

    private String check(long course, QuestionForm form) {
        if (form == null) throw invalid("题目不能为空");
        var violations = validator.validate(form);
        if (!violations.isEmpty()) {
            var error = violations.iterator().next();
            throw invalid(error.getPropertyPath() + " " + error.getMessage());
        }
        if (form.kpId() != null && mapper.knowledgePoint(form.kpId(), course) == 0) {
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
