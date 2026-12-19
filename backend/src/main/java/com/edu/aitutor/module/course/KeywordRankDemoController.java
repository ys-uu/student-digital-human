package com.edu.aitutor.module.course;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
@RequestMapping("/api/v1/demo/keyword-rank-search")
public class KeywordRankDemoController {
    private final KeywordRankDemoService demo;

    public KeywordRankDemoController(KeywordRankDemoService demo) {
        this.demo = demo;
    }

    @GetMapping
    public Result<KeywordRankDemoService.DemoPage> search(
            @RequestParam(defaultValue = KeywordRankDemoService.DEMO_KEYWORD) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "" + KeywordRankDemoService.DEFAULT_PAGE_SIZE) int size) {
        return Result.success(demo.search(keyword, page, size));
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class})
    public Result<Void> invalidPageParameters() {
        return Result.error(ErrorCode.PARAM_ERROR, "页码必须是有效整数，每页条数必须在 1 到 100 之间");
    }
}
