# 成员 C · 代码定位附录
[返回业务与联调指南](member-c-defense.md)
按当前 HEAD 的非合并提交统计。文件参与记录不代表整份代码归个人。行号指当前工作树，点击可在支持行锚点的查看器中定位。
## 提交证据
- 539d8e3 feat: 整合三端工作台入口，完善作业筛选、提交名单与返回导航
- c9f2043 更新课程推荐、作业处理和教师学情分析，修复教师端返回跳转并补充测试
- 7243cd2 chore: 忽略本地备份目录与 IDE 运行配置
- df80fb3 feat(chat,wrong-book): 课程知识库可用性统一校验与错题专项练习
- 4cd5501 feat(enrollment): 完善学院分类、课程模板、教师授课分配与学生班级视图
- 4b82498 feat(homework): 完善作业模块日志与回归测试
- bf257c4 feat(homework): 完成成员 C 一期交付
- 712e5a1 feat(homework): add student exam paper browsing
- f89910b Add custom courses and personalized recommendations
- af3426c feat(security): 新增反爬虫与接口防刷体系

## 作业与试卷接口清单
每个入口先看下一行权限注解，再看方法体调用的服务。路径含类级前缀。

|请求|入口|调用|
|---|---|---|
|GET `/api/v1/exam-papers`|[ExamPaperController L32](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L32)|service.list|
|GET `/api/v1/exam-papers/courses`|[ExamPaperController L38](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L38)|service.courses|
|GET `/api/v1/exam-papers/{paperId}`|[ExamPaperController L44](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L44)|ss.hasRole, ss.hasPerm, service.detail|
|GET `/api/v1/teacher/questions`|[HomeworkQuestionController L38](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L38)|service.list|
|GET `/api/v1/teacher/questions/courses`|[HomeworkQuestionController L48](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L48)|service.banks|
|GET `/api/v1/teacher/questions/shared/categories`|[HomeworkQuestionController L54](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L54)|service.sharedCategories|
|GET `/api/v1/teacher/questions/shared`|[HomeworkQuestionController L60](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L60)||
|POST `/api/v1/teacher/questions/shared/copy`|[HomeworkQuestionController L74](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L74)|service.copyShared|
|POST `/api/v1/teacher/questions`|[HomeworkQuestionController L81](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L81)|service.add|
|POST `/api/v1/teacher/questions/batch-import`|[HomeworkQuestionController L91](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L91)|service.batch|
|PUT `/api/v1/teacher/questions/{questionId}`|[HomeworkQuestionController L98](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L98)|service.edit|
|DELETE `/api/v1/teacher/questions/{questionId}`|[HomeworkQuestionController L106](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L106)|service.delete|
|GET `/api/v1/wrong-book`|[HomeworkWrongController L30](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L30)|service.list|
|GET `/api/v1/wrong-book/stats`|[HomeworkWrongController L40](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L40)|service.stats|
|POST `/api/v1/wrong-book/{id}/resolve`|[HomeworkWrongController L48](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L48)|service.resolve|
|PATCH `/api/v1/wrong-book/{id}/mastery`|[HomeworkWrongController L56](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L56)|service.setMastery, form.status|
|GET `/api/v1/wrong-book/topics`|[HomeworkWrongController L69](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L69)|service.topics|
|GET `/api/v1/questions/{id}/similar`|[HomeworkWrongController L75](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L75)|service.practice|
|GET `/api/v1/questions/{id}/retry`|[HomeworkWrongController L82](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L82)|service.practice|
|POST `/api/v1/questions/{id}/practice`|[HomeworkWrongController L91](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L91)|service.submitPractice, form.questionId, form.userAnswer|
|GET `/api/v1/homeworks`|[StudentHomeworkController L43](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L43)|homeworkService.list|
|GET `/api/v1/homeworks/{homeworkId}`|[StudentHomeworkController L48](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L48)|work.detail|
|POST `/api/v1/homeworks/{homeworkId}/start`|[StudentHomeworkController L55](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L55)|work.start|
|GET `/api/v1/homeworks/{homeworkId}/submission`|[StudentHomeworkController L61](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L61)|work.submission|
|POST `/api/v1/homeworks/submissions/{submissionId}/answers`|[StudentHomeworkController L68](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L68)|work.answer|
|POST `/api/v1/homeworks/submissions/{submissionId}/submit`|[StudentHomeworkController L75](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L75)|work.submit, form.answers|
|GET `/api/v1/teacher/homeworks/courses`|[TeacherHomeworkController L31](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L31)|service.courses|
|GET `/api/v1/teacher/homeworks`|[TeacherHomeworkController L37](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L37)|service.list|
|GET `/api/v1/teacher/homeworks/{homeworkId}`|[TeacherHomeworkController L47](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L47)|service.detail|
|POST `/api/v1/homeworks`|[TeacherHomeworkController L54](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L54)|service.publish|
|PUT `/api/v1/teacher/homeworks/{homeworkId}`|[TeacherHomeworkController L61](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L61)|service.edit|
|DELETE `/api/v1/teacher/homeworks/{homeworkId}`|[TeacherHomeworkController L68](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L68)|service.archive|
|GET `/api/v1/teacher/homeworks/{homeworkId}/submissions`|[TeacherHomeworkController L75](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L75)|service.submissions|
|GET `/api/v1/teacher/homeworks/submissions/{submissionId}`|[TeacherHomeworkController L85](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L85)|service.review|
|PATCH `/api/v1/homeworks/submissions/{submissionId}/grade`|[TeacherHomeworkController L92](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L92)|service.grade|
|GET `/api/v1/teacher/homeworks/{homeworkId}/stats`|[TeacherHomeworkController L98](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L98)|service.stats|

## 逐文件索引
以下列出当前文件的接口、方法、关键注解和部分 SQL 入口，长文件以业务方法为主。未列出的方法可按文件名跳转。

### [README.md](../README.md)

参与提交 4cd5501, f89910b  
从文件首行查看配置、定义或说明。

### [backend/pom.xml](../backend/pom.xml)

关联代码 · 未计入个人提交  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/AitutorApplication.java](../backend/src/main/java/com/edu/aitutor/AitutorApplication.java)

关联代码 · 未计入个人提交  
[main L14](../backend/src/main/java/com/edu/aitutor/AitutorApplication.java#L14)

### [backend/src/main/java/com/edu/aitutor/common/ErrorCode.java](../backend/src/main/java/com/edu/aitutor/common/ErrorCode.java)

参与提交 af3426c  
[ErrorCode L10](../backend/src/main/java/com/edu/aitutor/common/ErrorCode.java#L10)

### [backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java)

关联代码 · 未计入个人提交  
[handleBusiness L51](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L51) · [handleAccessDenied L59](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L59) · [handleAuthentication L69](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L69) · [handleValid L79](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L79) · [handleBind L88](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L88) · [handleConstraint L97](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L97) · [handleBadRequest L115](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L115) · [handleDataIntegrity L128](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L128) · [handleDatabaseFailure L150](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L150) · [handleException L162](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L162) · [databaseFailure L172](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L172) · [operationOf L174](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L174) · [warnParamInvalid L183](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L183) · [isWrite L197](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L197) · [operationOf L206](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L206) · [uriOf L211](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L211) · [methodOf L215](../backend/src/main/java/com/edu/aitutor/common/GlobalExceptionHandler.java#L215)

### [backend/src/main/java/com/edu/aitutor/common/RedisKeys.java](../backend/src/main/java/com/edu/aitutor/common/RedisKeys.java)

参与提交 af3426c  
[RedisKeys L9](../backend/src/main/java/com/edu/aitutor/common/RedisKeys.java#L9)

### [backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerConfig.java](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerConfig.java)

关联代码 · 未计入个人提交  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java)

关联代码 · 未计入个人提交  
[Rule L74](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java#L74) · [Rule L77](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java#L77)

### [backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java)

关联代码 · 未计入个人提交  
[init L33](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L33) · [generateToken L55](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L55) · [generateAccessToken L59](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L59) · [generateRefreshToken L63](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L63) · [buildToken L67](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L67) · [parseToken L82](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L82) · [verifyToken L93](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L93) · [getUserId L101](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L101) · [getRemainingExpirationMillis L108](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L108) · [getAccessExpirationSeconds L112](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L112)

### [backend/src/main/java/com/edu/aitutor/framework/log/TraceIdFilter.java](../backend/src/main/java/com/edu/aitutor/framework/log/TraceIdFilter.java)

关联代码 · 未计入个人提交  
[doFilterInternal L33](../backend/src/main/java/com/edu/aitutor/framework/log/TraceIdFilter.java#L33)

### [backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java)

关联代码 · 未计入个人提交  
[AntiCrawlerFilter L44](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L44) · [shouldNotFilter L53](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L53) · [doFilterInternal L65](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L65) · [matchRule L130](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L130) · [isBadUserAgent L143](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L143) · [matchesAny L166](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L166) · [addSecurityHeaders L178](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L178) · [writeError L188](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L188)

### [backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java)

关联代码 · 未计入个人提交  
[AntiCrawlerGuard L27](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L27) · [isBanned L35](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L35) · [getBanRemainingSeconds L44](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L44) · [recordViolation L55](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L55) · [ban L80](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L80) · [checkRateLimit L101](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L101) · [assertLoginAllowed L126](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L126) · [recordLoginFailure L151](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L151) · [clearLoginFailure L184](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L184) · [toLong L195](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L195) · [humanDuration L199](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L199) · [mask L206](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L206) · [RateLimitResult L216](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L216) · [allowed L218](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L218)

### [backend/src/main/java/com/edu/aitutor/framework/security/JwtAuthenticationFilter.java](../backend/src/main/java/com/edu/aitutor/framework/security/JwtAuthenticationFilter.java)

关联代码 · 未计入个人提交  
[doFilterInternal L35](../backend/src/main/java/com/edu/aitutor/framework/security/JwtAuthenticationFilter.java#L35) · [resolveToken L70](../backend/src/main/java/com/edu/aitutor/framework/security/JwtAuthenticationFilter.java#L70)

### [backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java)

关联代码 · 未计入个人提交  
[filterChain L53](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L53) · [internalTokenFilterRegistration L98](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L98) · [jwtFilterRegistration L110](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L110) · [corsConfigurationSource L122](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L122) · [passwordEncoder L138](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L138)

### [backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java)

关联代码 · 未计入个人提交  
[AntiCrawlerRedisRepository L57](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L57) · [banExists L66](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L66) · [getBanTtlSeconds L74](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L74) · [saveBan L83](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L83) · [incrementViolation L93](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L93) · [expireViolation L102](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L102) · [deleteViolation L109](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L109) · [executeSlidingWindow L119](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L119) · [incrementAndExpire L135](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L135) · [setMarker L147](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L147) · [getTtlSeconds L154](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L154) · [delete L162](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L162)

### [backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java)

关联代码 · 未计入个人提交  
[ClientIpUtil L30](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L30) · [resolve L33](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L33) · [isPrivateOrLoopback L58](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L58) · [valid L72](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L72) · [normalize L87](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L87)

### [backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java](../backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java)

关联代码 · 未计入个人提交  
[WebSocketHandshakeInterceptor L18](../backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java#L18) · [beforeHandshake L23](../backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java#L23) · [afterHandshake L45](../backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java#L45)

### [backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java)

关联代码 · 未计入个人提交  
[around L64](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L64) · [verifyBizLog L118](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L118) · [fillRequestInfo L135](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L135) · [fillCurrentUser L158](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L158) · [fillAnonymousOperator L171](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L171) · [serializeArgs L177](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L177) · [truncate L185](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L185)

### [backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java)

关联代码 · 未计入个人提交  
[login L57](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L57) · [activate L66](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L66) · [sendSmsCode L73](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L73) · [smsLogin L87](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L87) · [refresh L99](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L99) · [me L106](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L106) · [logout L112](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L112) · [updateMe L123](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L123) · [assertSameOrigin L131](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L131) · [resolveToken L139](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L139)

### [backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java)

关联代码 · 未计入个人提交  
[loginByPassword L81](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L81) · [activate L117](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L117) · [loginBySms L161](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L161) · [refresh L193](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L193) · [me L230](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L230) · [logout L239](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L239) · [updateProfile L269](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L269) · [afterLogin L303](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L303) · [buildLoginTokenVO L317](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L317) · [buildRefreshTokenVO L346](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L346) · [writeRefreshCookie L359](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L359) · [resolveRefreshCookie L374](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L374) · [buildUserInfoVO L390](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L390) · [passwordLoginType L397](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L397) · [recordLog L401](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L401) · [blankToNull L426](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L426)

### [backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java)

参与提交 df80fb3  
[getAvatarConfig L48](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L48) · [updateAvatarConfig L55](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L55) · [greeting L61](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L61) · [createSession L69](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L69) · [listSessions L76](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L76) · [sessionDetail L88](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L88) · [feedback L96](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L96) · [closeSession L106](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L106) · [deleteSession L120](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L120) · [availableCourses L127](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L127) · [courseKb L132](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L132) · [switchCourseKb L150](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L150)

### [backend/src/main/java/com/edu/aitutor/module/chat/dto/ChatSessionCreateRequest.java](../backend/src/main/java/com/edu/aitutor/module/chat/dto/ChatSessionCreateRequest.java)

参与提交 df80fb3  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/module/chat/dto/SwitchCourseKbRequest.java](../backend/src/main/java/com/edu/aitutor/module/chat/dto/SwitchCourseKbRequest.java)

参与提交 df80fb3  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java)

参与提交 df80fb3  
[CourseOption L11](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L11) · [cast L16](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L16) · [cast L17](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L17) · [min L26](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L26) · [listAvailable L36](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L36) · [findAvailable L39](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L39)

### [backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java)

参与提交 df80fb3  
[loadContext L60](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L60) · [saveMessages L108](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L108) · [parseId L167](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L167) · [nullToEmpty L175](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L175) · [nvl L179](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L179) · [truncate L183](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L183) · [toJson L190](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatInternalService.java#L190)

### [backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java)

参与提交 df80fb3  
[getAvatarConfig L66](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L66) · [updateAvatarConfig L84](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L84) · [greeting L151](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L151) · [createSession L172](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L172) · [listSessions L192](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L192) · [sessionDetail L217](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L217) · [feedback L235](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L235) · [closeSession L255](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L255) · [switchCourseKb L288](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L288) · [deleteSession L319](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L319) · [requireOwnedSession L336](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L336) · [defaultTitle L349](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L349) · [hasText L354](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L354) · [toSessionVO L359](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L359) · [toMessageVO L376](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L376) · [toAvatarVO L391](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L391) · [builtinDefaultConfig L406](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L406) · [toJson L421](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L421) · [fromJson L430](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L430) · [availableCourses L442](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L442) · [resolveKbId L446](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L446) · [findCourseKb L455](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L455)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseController.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java)

参与提交 f89910b  
[CourseController L51](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L51) · [recommendations L57](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L57) · [searchPublishedCourses L63](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L63) · [searchPublishedCoursesAfter L72](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L72) · [closePublishedCourseSearchCursor L83](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L83) · [suggestPublishedCourses L90](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L90) · [discoverCustomCourses L98](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L98) · [publishedCourse L104](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L104) · [selectedCourses L110](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L110) · [react L116](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L116) · [create L123](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L123) · [recentCustomCourses L129](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L129) · [customCourseClasses L136](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L136) · [createCustomClass L144](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L144) · [updateCustomCourse L152](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L152) · [setPublication L159](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L159) · [invalidInput L166](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L166)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseData.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java)

参与提交 c9f2043, f89910b  
[CourseData L18](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L18) · [NewCourse L20](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L20) · [CustomCourse L29](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L29) · [CustomCourseOverview L34](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L34) · [StudentCustomCourse L40](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L40) · [StudentCustomClass L45](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L45) · [StudentCustomCourseRow L50](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L50) · [StudentCustomClassRow L54](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L54) · [UpdateCourse L60](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L60) · [PublishedCourse L67](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L67) · [withHeat L70](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L70) · [CourseIndexDocument L76](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L76) · [CourseSearchPage L79](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L79) · [CourseCursorPage L81](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L81) · [CourseSearchResult L83](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L83) · [CourseHighlight L85](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L85) · [CourseHighlightSegment L87](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L87) · [Reaction L91](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L91) · [Publication L94](../backend/src/main/java/com/edu/aitutor/module/course/CourseData.java#L94)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java)

参与提交 df80fb3, f89910b  
[WindowSignal L11](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L11) · [coalesce L15](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L15) · [latestEventId L18](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L18) · [coalesce L35](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L35) · [currentWindow L55](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L55)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java)

参与提交 f89910b  
[Item L44](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L44) · [add L47](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L47) · [User L53](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L53) · [Features L55](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L55) · [CourseFeatureStore L69](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L69) · [createOnlineReads L85](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L85) · [refresh L99](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L99) · [read L132](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L132) · [stopOnlineReads L145](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L145) · [readSnapshot L149](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L149) · [replaceSnapshot L158](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L158) · [userField L168](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L168) · [warn L172](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L172)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java)

参与提交 c9f2043, f89910b  
[recall L59](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L59) · [publishedCoursesForIndex L70](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L70) · [publishedCourseForIndex L78](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L78) · [courseIdsForTeacher L81](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L81) · [searchResults L91](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L91) · [publishedCourse L95](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L95) · [selectedCourses L103](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L103) · [publishedByCode L107](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L107) · [lockPublishedCourse L110](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L110) · [ensureReaction L116](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L116) · [setReaction L124](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L124) · [insertCustomCourse L134](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L134) · [customCourseCodeExists L138](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L138) · [customCourse L141](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L141) · [lockCustomCourse L144](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L144) · [recentCustomCourseOverviews L160](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L160) · [findOwnedCourse L163](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L163) · [ownsCustomCourse L166](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L166) · [setPublication L173](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L173) · [ownedCourse L177](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L177) · [updateCustomCourse L188](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L188) · [discoverCustomCourses L202](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L202) · [customCourseClassesForStudent L228](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L228)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java)

参与提交 f89910b  
[CourseRecommendationService L22](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L22) · [recommend L27](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L27) · [diversify L71](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L71) · [score L88](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L88) · [item L95](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L95)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java)

关联代码 · 未计入个人提交  
[CourseSearchCanalConsumer L26](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L26) · [startAfterBackfill L35](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L35) · [onMessage L45](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L45) · [collectChanges L58](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L58) · [addAffectedId L87](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L87) · [parseId L101](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L101)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseSearchKafkaConfig.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchKafkaConfig.java)

关联代码 · 未计入个人提交  
[courseSearchChangesTopic L24](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchKafkaConfig.java#L24) · [courseSearchKafkaListenerContainerFactory L30](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchKafkaConfig.java#L30)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java)

参与提交 c9f2043  
[CourseSearchService L68](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L68) · [searchCode L90](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L90) · [search L101](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L101) · [searchAfter L124](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L124) · [closeCursor L203](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L203) · [openPit L219](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L219) · [closePit L227](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L227) · [closePitAfterFailure L232](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L232) · [cursorFingerprint L241](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L241) · [encodeCursor L251](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L251) · [decodeCursor L266](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L266) · [cursorSortValues L295](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L295) · [IllegalArgumentException L301](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L301) · [invalidCursor L307](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L307) · [isExpiredPit L311](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L311) · [suggest L317](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L317) · [initializeOnStartup L344](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L344) · [synchronizePublication L366](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L366) · [prepareCanalConsumer L390](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L390) · [synchronizeFromMysql L395](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L395) · [findHits L413](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L413) · [searchEs L432](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L432) · [parseHits L439](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L439) · [parseHighlights L445](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L445) · [fuseHits L451](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L451) · [queryBody L485](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L485) · [typoQueryBody L495](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L495) · [lexicalBody L523](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L523) · [vectorQueryBody L543](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L543) · [suggestionBody L556](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L556) · [compactKeyword L588](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L588) · [parseHighlights L592](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L592) · [parseSegments L604](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L604) · [ensureInitialized L626](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L626) · [clearIndexDocuments L641](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L641) · [ensureIndexExists L655](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L655) · [indexDefinition L673](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L673) · [bulkIndex L704](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L704) · [bulkIndexErrorSummary L729](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L729) · [indexDocument L749](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L749) · [embeddingText L756](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L756) · [indexSource L763](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L763) · [writeJson L775](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L775) · [SearchHit L783](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L783) · [CursorState L785](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L785) · [SearchResponse L788](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L788) · [RankedHit L798](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L798)

### [backend/src/main/java/com/edu/aitutor/module/course/CourseService.java](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java)

参与提交 4cd5501, f89910b  
[CourseService L41](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L41) · [recommendations L52](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L52) · [searchPublishedCourses L56](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L56) · [searchPublishedCoursesAfter L61](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L61) · [closePublishedCourseSearchCursor L66](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L66) · [suggestPublishedCourses L70](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L70) · [publishedCourse L74](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L74) · [selectedCourses L80](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L80) · [recentCustomCourses L84](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L84) · [customCourseClasses L89](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L89) · [createCustomClass L96](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L96) · [requireOwnedCourse L115](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L115) · [generateUniqueClassCode L123](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L123) · [create L134](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L134) · [generateUniqueCourseCode L149](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L149) · [discoverCustomCourses L161](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L161) · [updateCustomCourse L183](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L183) · [setPublication L194](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L194) · [react L203](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L203) · [requireActiveTemplate L222](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L222)

### [backend/src/main/java/com/edu/aitutor/module/dashboard/mq/DashboardEventConsumer.java](../backend/src/main/java/com/edu/aitutor/module/dashboard/mq/DashboardEventConsumer.java)

关联代码 · 未计入个人提交  
[DashboardEventConsumer L28](../backend/src/main/java/com/edu/aitutor/module/dashboard/mq/DashboardEventConsumer.java#L28) · [onRefresh L35](../backend/src/main/java/com/edu/aitutor/module/dashboard/mq/DashboardEventConsumer.java#L35)

### [backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java)

参与提交 4cd5501  
[EnrollmentController L32](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L32) · [colleges L38](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L38) · [catalogTeachers L44](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L44) · [setTeachers L50](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L50) · [templates L57](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L57) · [teachingCourses L63](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L63) · [classes L69](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L69) · [createClass L76](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L76) · [deleteClass L82](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L82) · [courseCatalog L89](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L89) · [createCourseCatalog L95](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L95) · [courses L101](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L101) · [createCourseOffering L107](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L107) · [deleteCourse L113](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L113) · [assignCourse L120](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L120) · [accounts L127](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L127) · [students L134](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L134) · [assignStudents L140](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L140) · [studentClasses L147](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L147) · [requestJoin L159](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L159) · [requestJoinByCode L167](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L167) · [pendingSummary L173](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L173) · [pending L179](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L179) · [review L188](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L188) · [teacherClasses L196](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L196) · [teacherClassStudents L203](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L203) · [invalidInput L209](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L209)

### [backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java)

参与提交 4cd5501  
[locate L58](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L58) · [studentClasses L74](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L74) · [countStudentClasses L79](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L79) · [classCourses L100](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L100) · [exists L106](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L106) · [exists L107](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L107) · [hasActiveCourse L113](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L113) · [reviewers L124](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L124) · [hasPending L127](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L127) · [latest L134](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L134) · [application L137](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L137) · [insertApplication L141](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L141) · [review L147](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L147) · [closePendingForDeletedClass L153](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L153) · [pendingSummary L156](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L156) · [pending L160](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L160)

### [backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java)

参与提交 4cd5501  
[classes L21](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L21) · [courses L32](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L32) · [courseCatalog L38](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L38) · [accounts L46](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L46) · [students L55](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L55) · [teacherClasses L68](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L68) · [exists L71](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L71) · [teacherHasClass L79](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L79) · [teacherStudents L92](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L92) · [exists L96](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L96) · [teacherCoversStudent L105](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L105) · [activeAccount L108](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L108) · [insertClass L115](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L115) · [insertCourseCatalog L124](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L124) · [lockActiveCatalog L128](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L128) · [insertCourseOffering L135](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L135) · [lockCourse L139](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L139) · [trim L142](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L142) · [colleges L150](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L150) · [catalogTeachers L157](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L157) · [lockCatalog L160](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L160) · [assignedTeachers L163](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L163) · [clearTeachers L166](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L166) · [addTeacher L169](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L169) · [lockTeacherBinding L172](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L172) · [templates L180](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L180) · [teachingCourses L192](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L192) · [exists L195](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L195) · [teacherHasOfficialCourse L198](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L198) · [hasHomework L201](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L201) · [updateCourseAssignment L204](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L204) · [lockClass L207](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L207) · [classIdByCode L211](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L211) · [classCodeExists L214](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L214) · [insertCustomClass L225](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L225) · [customCourseClasses L244](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L244) · [exists L247](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L247) · [joined L250](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L250) · [addStudent L256](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L256) · [lockExistingClass L259](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L259) · [hasCourses L262](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L262) · [hasClassHomework L265](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L265) · [deleteClass L268](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L268) · [deleteCourse L271](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/EnrollmentMapper.java#L271)

### [backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java)

参与提交 4cd5501  
[EnrollmentData L20](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L20) · [NewClass L25](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L25) · [NewCourseCatalog L32](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L32) · [TeachingStaff L43](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L43) · [CatalogTeacher L44](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L44) · [TeachingCourse L45](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L45) · [NewCourseOffering L48](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L48) · [CourseAssignment L55](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L55) · [AssignStudents L56](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L56) · [Review L57](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L57) · [Account L65](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L65) · [ClassInfo L66](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L66) · [TeacherClassView L67](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L67) · [NewCustomClass L69](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L69) · [CustomClassView L72](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L72) · [JoinByCode L74](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L74) · [CourseCatalogView L75](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L75) · [Course L77](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L77) · [CourseView L78](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L78) · [ClassState L81](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L81) · [ClassCourse L83](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L83) · [StudentClass L84](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L84) · [Application L86](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L86) · [PendingApplication L87](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L87) · [PendingSummary L88](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L88) · [JoinRequested L89](../backend/src/main/java/com/edu/aitutor/module/enrollment/model/EnrollmentData.java#L89)

### [backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java)

参与提交 4cd5501  
[EnrollmentService L37](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L37) · [classes L45](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L45) · [courses L49](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L49) · [courseCatalog L53](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L53) · [accounts L57](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L57) · [students L61](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L61) · [teacherClasses L66](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L66) · [teacherClassStudents L72](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L72) · [createClass L79](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L79) · [deleteClass L96](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L96) · [colleges L110](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L110) · [requireCollege L114](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L114) · [catalogTeachers L118](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L118) · [templates L122](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L122) · [teachingCourses L126](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L126) · [createCourseCatalog L131](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L131) · [setTeachers L141](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L141) · [addTeachers L150](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L150) · [requireTeacher L157](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L157) · [createCourseOffering L166](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L166) · [deleteCourse L176](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L176) · [assignCourse L194](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L194) · [assignStudents L225](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L225) · [studentClasses L238](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L238) · [requestJoin L251](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L251) · [requestJoinByCode L277](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L277) · [notifyTeachers L290](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L290) · [pendingSummary L302](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L302) · [pending L307](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L307) · [review L312](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L312) · [lockActiveClass L340](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L340) · [requireAccount L346](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L346) · [missing L352](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L352) · [invalid L356](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L356)

### [backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java)

关联代码 · 未计入个人提交  
[presign L37](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java#L37) · [confirm L44](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java#L44) · [downloadUrl L51](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java#L51) · [page L57](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java#L57)

### [backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java)

关联代码 · 未计入个人提交  
[presignedPutUrl L12](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L12) · [presignedGetUrl L15](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L15) · [presignedDownloadUrl L31](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L31) · [objectExists L34](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L34)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java)

参与提交 712e5a1  
[ExamPaperController L28](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L28) · [list L34](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L34) · [courses L40](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L40) · [detail L46](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L46)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java)

参与提交 bf257c4  
[HomeworkQuestionController L34](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L34) · [list L40](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L40) · [courses L50](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L50) · [sharedCategories L56](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L56) · [shared L62](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L62) · [copy L76](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L76) · [add L83](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L83) · [batch L93](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L93) · [edit L100](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L100) · [delete L108](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L108) · [user L113](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkQuestionController.java#L113)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdvice.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdvice.java)

参与提交 c9f2043, 4b82498  
[invalidInput L21](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdvice.java#L21)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java)

参与提交 df80fb3, bf257c4  
[HomeworkWrongController L26](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L26) · [list L32](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L32) · [stats L42](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L42) · [resolve L50](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L50) · [mastery L58](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L58) · [Mastery L63](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L63) · [user L65](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L65) · [topics L71](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L71) · [similar L77](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L77) · [retry L84](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L84) · [PracticeForm L88](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L88) · [practice L94](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkWrongController.java#L94)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java)

参与提交 bf257c4  
[StudentHomeworkController L37](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L37) · [list L44](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L44) · [detail L50](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L50) · [start L57](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L57) · [submission L63](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L63) · [answer L70](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L70) · [submit L77](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L77)

### [backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java)

参与提交 539d8e3, 4b82498, bf257c4  
[TeacherHomeworkController L27](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L27) · [courses L33](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L33) · [list L39](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L39) · [detail L49](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L49) · [publish L56](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L56) · [edit L63](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L63) · [archive L70](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L70) · [submissions L77](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L77) · [review L87](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L87) · [grade L94](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L94) · [stats L100](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L100) · [user L104](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L104)

### [backend/src/main/java/com/edu/aitutor/module/homework/dto/ExamPaperQuery.java](../backend/src/main/java/com/edu/aitutor/module/homework/dto/ExamPaperQuery.java)

参与提交 712e5a1  
[ExamPaperQuery L8](../backend/src/main/java/com/edu/aitutor/module/homework/dto/ExamPaperQuery.java#L8)

### [backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java)

参与提交 bf257c4  
[HomeworkForms L14](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L14) · [Form L17](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L17) · [Choice L31](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L31) · [Answer L39](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L39) · [Draft L48](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L48) · [Submit L50](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L50) · [Grade L53](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L53) · [QuestionForm L60](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L60) · [Import L71](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L71) · [SharedCopy L78](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L78)

### [backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkListQuery.java](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkListQuery.java)

关联代码 · 未计入个人提交  
[HomeworkListQuery L8](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkListQuery.java#L8)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java)

参与提交 712e5a1  
[count L43](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L43) · [list L48](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L48) · [cast L52](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L52) · [courses L55](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L55) · [detail L58](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L58) · [cast L61](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L61) · [cast L62](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L62) · [json_table L64](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L64) · [questions L74](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L74) · [DetailRow L76](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L76) · [QuestionRow L80](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L80)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java)

参与提交 539d8e3  
[coalesce L14](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L14) · [courses L28](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L28) · [lockTeachingCourse L35](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L35) · [teachingCourse L43](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L43) · [lockHomework L48](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L48) · [assignment L51](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L51) · [count L54](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L54) · [membership L59](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L59) · [teacherList L85](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L85) · [teacherCount L90](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L90) · [insert L100](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L100) · [edit L110](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L110) · [archive L114](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L114) · [items L123](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L123) · [clearItems L126](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L126) · [saveItem L134](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L134)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java)

参与提交 bf257c4  
[coalesce L14](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L14) · [scope L28](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L28) · [cast L31](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L31) · [cast L36](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L36) · [courses L39](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L39) · [customCourse L42](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L42) · [lockCustomCourse L45](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L45) · [list L50](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L50) · [count L53](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L53) · [referencedIds L61](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L61) · [validIds L71](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L71) · [references L74](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L74) · [knowledgePoint L77](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L77) · [insert L86](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L86) · [edit L94](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L94) · [remove L97](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L97) · [BankCourse L99](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkQuestionMapper.java#L99)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java)

参与提交 bf257c4  
[submissions L27](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java#L27) · [submissionAnswers L46](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java#L46) · [practiceAnswers L59](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java#L59)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java)

参与提交 539d8e3, df80fb3  
[submission L21](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L21) · [studentSubmission L24](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L24) · [coalesce L30](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L30) · [cast L34](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L34) · [coalesce L35](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L35) · [missing L39](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L39) · [missingCount L43](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L43) · [submissions L49](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L49) · [submittedCount L52](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L52) · [startedCount L55](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L55) · [start L62](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L62) · [max L69](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L69) · [answers L75](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L75) · [insertAnswer L84](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L84) · [updateAnswer L95](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L95) · [finalizeDraft L102](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L102) · [submit L111](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L111) · [grade L119](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L119) · [count L123](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L123) · [statistics L132](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L132) · [max L139](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L139) · [judgedCounts L149](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L149) · [finalScores L156](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L156)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java)

参与提交 df80fb3, bf257c4  
[addWrong L35](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L35) · [list L47](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L47) · [count L51](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L51) · [count L58](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L58) · [count L61](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L61) · [statistics L67](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L67) · [wrong L70](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L70) · [setMastery L80](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L80) · [topics L85](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L85) · [source L88](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L88) · [length L96](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L96) · [abs L102](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L102) · [practice L111](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L111) · [savePractice L119](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L119)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java)

参与提交 bf257c4  
[concat L15](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L15) · [categories L43](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L43) · [count L46](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L46) · [list L58](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L58) · [count L63](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L63) · [available L68](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L68) · [count L71](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L71) · [inCourse L76](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L76) · [copy L88](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L88) · [Category L90](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L90) · [Row L92](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/SharedQuestionMapper.java#L92)

### [backend/src/main/java/com/edu/aitutor/module/homework/mapper/StudentHomeworkMapper.java](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/StudentHomeworkMapper.java)

关联代码 · 未计入个人提交  
[countVisible L49](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/StudentHomeworkMapper.java#L49) · [findVisible L73](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/StudentHomeworkMapper.java#L73)

### [backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java)

关联代码 · 未计入个人提交  
[HomeworkData L10](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L10) · [Course L18](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L18) · [TeacherSummary L20](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L20) · [Assignment L25](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L25) · [Question L31](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L31) · [Item L36](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L36) · [isObjective L40](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L40) · [Submission L45](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L45) · [isSubmitted L50](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L50) · [Response L55](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L55) · [Statistics L59](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L59) · [ErrorCount L61](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L61) · [WrongItem L63](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L63) · [MasteryCount L69](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkData.java#L69)

### [backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkStudyData.java](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkStudyData.java)

参与提交 bf257c4  
[HomeworkStudyData L7](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkStudyData.java#L7) · [Submission L12](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkStudyData.java#L12) · [JudgedAnswer L18](../backend/src/main/java/com/edu/aitutor/module/homework/model/HomeworkStudyData.java#L18)

### [backend/src/main/java/com/edu/aitutor/module/homework/model/QuestionBankScope.java](../backend/src/main/java/com/edu/aitutor/module/homework/model/QuestionBankScope.java)

参与提交 bf257c4  
[QuestionBankScope L3](../backend/src/main/java/com/edu/aitutor/module/homework/model/QuestionBankScope.java#L3) · [of L4](../backend/src/main/java/com/edu/aitutor/module/homework/model/QuestionBankScope.java#L4) · [id L8](../backend/src/main/java/com/edu/aitutor/module/homework/model/QuestionBankScope.java#L8)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java)

参与提交 712e5a1  
[ExamPaperService L21](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L21) · [list L27](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L27) · [courses L35](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L35) · [detail L40](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L40)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java)

关联代码 · 未计入个人提交  
[student L20](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L20) · [teacher L29](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L29) · [lock L36](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L36) · [course L40](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L40) · [canAnswer L47](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L47) · [displayStatus L51](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L51)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java)

参与提交 c9f2043, 4b82498, bf257c4  
[HomeworkQuestionService L41](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L41) · [list L51](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L51) · [add L61](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L61) · [edit L69](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L69) · [delete L76](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L76) · [batch L83](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L83) · [sharedCategories L116](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L116) · [banks L120](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L120) · [sharedQuestions L125](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L125) · [copyShared L137](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L137) · [requireBank L159](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L159) · [editable L169](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L169) · [check L178](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L178)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java)

参与提交 4b82498  
[HomeworkRules L24](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L24) · [now L26](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L26) · [atZone L30](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L30) · [local L34](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L34) · [id L38](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L38) · [invalid L42](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L42) · [notFound L46](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L46) · [forbidden L50](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L50) · [matches L54](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L54) · [letters L68](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L68) · [truth L75](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L75) · [sameFill L82](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L82) · [normalized L95](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L95)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkStudyService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkStudyService.java)

参与提交 bf257c4  
[HomeworkStudyService L15](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkStudyService.java#L15) · [read L24](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkStudyService.java#L24)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java)

参与提交 4b82498  
[options L29](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L29) · [course L43](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L43) · [bank L47](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L47) · [detail L52](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L52) · [max L62](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L62) · [items L66](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L66) · [submission L78](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L78) · [max L85](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L85)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java)

参与提交 c9f2043, df80fb3, bf257c4  
[list L27](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L27) · [stats L35](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L35) · [resolve L42](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L42) · [setMastery L47](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L47) · [topics L55](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L55) · [source L59](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L59) · [practice L65](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L65) · [submitPractice L73](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L73)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkService.java)

关联代码 · 未计入个人提交  
[StudentHomeworkService L20](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkService.java#L20) · [list L25](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkService.java#L25)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java)

参与提交 c9f2043, 4b82498, bf257c4  
[StudentHomeworkWorkService L38](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L38) · [detail L47](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L47) · [submission L58](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L58) · [start L64](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L64) · [answer L84](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L84) · [saveAnswer L109](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L109) · [submit L136](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L136) · [saveDrafts L187](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L187) · [lockSubmission L203](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L203) · [requireOwnSubmission L210](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L210) · [requireOpen L216](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L216) · [judge L220](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L220) · [score L226](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L226)

### [backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java)

参与提交 539d8e3, df80fb3, bf257c4  
[TeacherHomeworkService L39](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L39) · [courses L48](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L48) · [list L52](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L52) · [detail L61](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L61) · [publish L68](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L68) · [edit L88](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L88) · [archive L119](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L119) · [submissions L130](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L130) · [review L142](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L142) · [grade L152](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L152) · [stats L178](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L178) · [requireSubmitted L202](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L202) · [subjectiveMax L208](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L208) · [validateChoices L216](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L216) · [ordered L228](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L228) · [sameItems L234](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L234) · [replaceItems L245](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L245) · [guide L253](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L253) · [distribution L257](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L257)

### [backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java)

参与提交 712e5a1  
[ExamPaperViews L11](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java#L11) · [Summary L15](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java#L15) · [Course L20](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java#L20) · [Detail L24](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java#L24) · [Question L30](../backend/src/main/java/com/edu/aitutor/module/homework/vo/ExamPaperViews.java#L30)

### [backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkListItemVO.java](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkListItemVO.java)

关联代码 · 未计入个人提交  
[HomeworkListItemVO L9](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkListItemVO.java#L9)

### [backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java)

参与提交 df80fb3  
[HomeworkViews L13](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L13) · [Course L16](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L16) · [Summary L19](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L19) · [Detail L25](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L25) · [Analysis L33](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L33) · [Item L37](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L37) · [Submission L44](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L44) · [Review L51](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L51) · [AnswerResult L55](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L55) · [BankQuestion L58](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L58) · [ImportError L64](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L64) · [ImportResult L67](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L67) · [Statistics L70](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L70) · [TopError L76](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L76) · [WrongItem L79](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L79) · [WrongStats L86](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L86) · [ScoreBand L88](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L88) · [QuestionRate L91](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L91) · [PracticeItem L94](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L94) · [PracticeResult L98](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L98) · [Topic L100](../backend/src/main/java/com/edu/aitutor/module/homework/vo/HomeworkViews.java#L100)

### [backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java)

参与提交 bf257c4  
[SharedQuestionViews L7](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java#L7) · [Category L10](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java#L10) · [BankCourse L13](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java#L13) · [Item L16](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java#L16) · [CopyResult L19](../backend/src/main/java/com/edu/aitutor/module/homework/vo/SharedQuestionViews.java#L19)

### [backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java)

关联代码 · 未计入个人提交  
[PrivateWebSocketHandler L71](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L71) · [afterConnectionEstablished L89](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L89) · [handleTextMessage L107](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L107) · [afterConnectionClosed L157](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L157) · [handleTransportError L166](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L166) · [handleSendMessage L194](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L194) · [handleRead L271](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L271) · [handleDelivered L319](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L319) · [handleResync L361](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L361) · [handleSync L418](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L418) · [currentUserId L442](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L442) · [send L456](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L456) · [sendError L473](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L473) · [toMap L483](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L483) · [parseLong L504](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L504) · [isBlank L519](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L519) · [closeQuietly L523](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L523)

### [backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java)

关联代码 · 未计入个人提交  
[listRoles L42](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L42) · [getRole L49](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L49) · [createRole L57](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L57) · [updateRole L67](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L67) · [deleteRole L77](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L77) · [permissionTree L85](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L85) · [rolePermissions L92](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L92) · [assignPermissions L100](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L100) · [pageUsers L109](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L109) · [assignUserRole L119](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L119)

### [backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java)

关联代码 · 未计入个人提交  
[PermissionCacheRedisRepository L29](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L29) · [find L38](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L38) · [save L54](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L54) · [evict L66](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L66) · [cacheKey L70](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L70)

### [backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java](../backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java)

参与提交 bf257c4  
[HomeworkStudyStatisticsService L15](../backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java#L15) · [summarize L24](../backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java#L24) · [Summary L44](../backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java#L44)

### [backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java)

参与提交 c9f2043  
[TeacherAnalyticsService L66](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L66) · [dashboard L78](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L78) · [classAnalysis L116](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L116) · [studentProfile L160](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L160) · [requireClassAccess L229](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L229) · [requireStudentAccess L235](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L235) · [classRiskStudents L247](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L247) · [classNameOf L288](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L288) · [mergeRisks L293](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L293) · [weightedMasteryByUser L311](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L311) · [buckets L329](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L329) · [sumMinutes L349](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L349) · [nullToZero L353](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L353)

### [backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java](../backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java)

参与提交 f89910b  
[batch L37](../backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java#L37) · [mine L51](../backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java#L51) · [queueStats L63](../backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java#L63)

### [backend/src/main/java/com/edu/aitutor/module/track/dto/TrackBatchRequest.java](../backend/src/main/java/com/edu/aitutor/module/track/dto/TrackBatchRequest.java)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/module/track/dto/TrackEventItem.java](../backend/src/main/java/com/edu/aitutor/module/track/dto/TrackEventItem.java)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/module/track/entity/TrackEvent.java](../backend/src/main/java/com/edu/aitutor/module/track/entity/TrackEvent.java)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java](../backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java)

参与提交 f89910b  
[insertBatch L30](../backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java#L30) · [publishedCustomCourseIds L40](../backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java#L40) · [statByUserAndRange L49](../backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java#L49) · [statPortraitByRange L75](../backend/src/main/java/com/edu/aitutor/module/track/mapper/TrackEventMapper.java#L75)

### [backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java)

参与提交 f89910b  
[consume L50](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L50) · [ingestToRedis L66](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L66) · [getMine L113](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L113) · [sumCntWindow L140](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L140) · [sumWindow L149](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L149) · [getQueueStats L172](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L172)

### [backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java)

参与提交 f89910b  
[recordClientBatch L38](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L38) · [isCourseEvent L70](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L70) · [recordBatch L78](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L78) · [afterCommit L101](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L101) · [enqueue L110](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L110)

### [backend/src/main/java/com/edu/aitutor/module/track/vo/FeatureVO.java](../backend/src/main/java/com/edu/aitutor/module/track/vo/FeatureVO.java)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [backend/src/main/resources/application-demo-db.yaml](../backend/src/main/resources/application-demo-db.yaml)

参与提交 df80fb3  
从文件首行查看配置、定义或说明。

### [backend/src/main/resources/application-dev.example.yaml](../backend/src/main/resources/application-dev.example.yaml)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [backend/src/main/resources/logback-spring.xml](../backend/src/main/resources/logback-spring.xml)

关联代码 · 未计入个人提交  
从文件首行查看配置、定义或说明。

### [backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java)

参与提交 df80fb3  
[ownedSession L27](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java#L27) · [createUsesOnlyAuthorizedCourseBinding L37](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java#L37) · [inaccessibleCourseCannotBeLookedUpCreatedOrSwitchedTo L49](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java#L49) · [courseWithoutLibraryAndClearingCourseBothClearBinding L61](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java#L61) · [retrievalRequiresMatchingCurrentBindingAndMembership L72](../backend/src/test/java/com/edu/aitutor/module/chat/service/ChatCourseTest.java#L72)

### [backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java)

参与提交 c9f2043  
[exactCodePreservesLeadingZeroAndRespectsSubjectAndPage L45](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L45) · [cursorSearchUsesPitAndStableSearchAfterWithoutRepeatingTiedScores L64](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L64) · [invalidCursorIsRejectedBeforeCallingElasticsearch L126](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L126) · [expiredPitCursorReturnsParameterErrorAndClosesThePit L137](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L137) · [explicitCursorCloseClosesItsPit L167](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L167) · [shortCursorPageTerminatesAndClosesPit L198](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L198) · [canalModeDisablesTheApplicationDirectWriteListener L231](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L231) · [startupContinuesAfterBulkItemFailureAndRetriesOnSearch L244](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L244) · [createsVectorAndCharacterMappingsAndFusesKeywordAndSemanticHits L293](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L293) · [resultFusionKeepsExactBm25AheadOfSemanticOnlyAndPreservesHighlights L340](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L340) · [typoSamplesUseCharacterNgramsForRecallButShortQueriesAvoidBroadMatches L356](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L356) · [suggestionsKeepPrefixFuzzyAndCharacterFallbackAndRecheckMysql L377](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L377) · [canalReplaysUpdatesAndDeletesUsingCurrentMysqlPublicationState L412](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L412) · [canalDoesNotHideEmbeddingOrElasticsearchWriteFailures L445](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L445) · [mockEmbeddings L467](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L467) · [indexDocument L477](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L477) · [publishedCourse L481](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L481) · [publishedCourse L486](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L486) · [expectCursorInitialization L491](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L491) · [expectIndexCleanup L498](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L498) · [expectSearches L505](../backend/src/test/java/com/edu/aitutor/module/course/CourseSearchServiceTest.java#L505)

### [backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java)

参与提交 4cd5501  
[newCatalogGeneratesCodeAndBindsDistinctTeachers L22](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java#L22) · [oneTeacherCanTeachSeveralDesignatedCourses L38](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java#L38) · [unassignedTeacherCannotCreateOrTakeOverOffering L48](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java#L48) · [existingOfferingProtectsTeacherBinding L62](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java#L62) · [collegeAndScopeApplyToBothPageAndCount L70](../backend/src/test/java/com/edu/aitutor/module/enrollment/EnrollmentServiceTest.java#L70)

### [backend/src/test/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdviceTest.java](../backend/src/test/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdviceTest.java)

参与提交 c9f2043, 4b82498  
[malformedWriteLogsOneSafeWarningWithTheResponseTrace L28](../backend/src/test/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdviceTest.java#L28) · [append L38](../backend/src/test/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdviceTest.java#L38)

### [backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java)

参与提交 df80fb3  
[normalizesSingleChoiceAndJudgment L13](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java#L13) · [multiSelectRequiresExactlyTheExpectedSet L21](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java#L21) · [fillAcceptsAlternativesAndBoundsNumericComparison L29](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java#L29) · [scoreBandsCompareExactPercentagesForFractionalFullMarks L37](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkRulesTest.java#L37)

### [backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java)

参与提交 c9f2043, 4b82498  
[captureInfo L42](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L42) · [copyLogsStartAndSummaryIncludingDuplicates L59](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L59) · [practiceLogsOriginAndTargetWithoutAnswer L74](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L74) · [answerAndSubmitLogOnlyJudgementsAndWholePaperCounts L86](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L86) · [mock L91](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L91) · [batchSummarizesAcceptedAndRejectedRows L118](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L118) · [malformedOptionsRetainSafeStackAndFallback L159](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkServiceLoggingTest.java#L159)

### [backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java)

参与提交 bf257c4  
[returnsSeparateSubmissionAndPracticeFactsFromMySql L20](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java#L20) · [decimal L31](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java#L31) · [decimal L32](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java#L32) · [decimal L36](../backend/src/test/java/com/edu/aitutor/module/homework/service/HomeworkStudyServiceMySqlTest.java#L36)

### [backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java](../backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java)

参与提交 bf257c4  
[limitsCountsToTheRequestedSubmissionAndKeepsFinalScoreSeparate L24](../backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java#L24) · [keepsPendingGradeAndEmptyDenominatorDistinctFromZero L40](../backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java#L40) · [submission L56](../backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java#L56) · [answer L61](../backend/src/test/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsServiceTest.java#L61)

### [backend/src/test/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsServiceTest.java](../backend/src/test/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsServiceTest.java)

参与提交 c9f2043  
[dashboardDeduplicatesRepeatedSignalsAcrossClasses L24](../backend/src/test/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsServiceTest.java#L24)

### [backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java)

参与提交 af3426c  
[setUp L36](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L36) · [chain L55](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L55) · [blockedUserAgentReturns403 L60](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L60) · [emptyUserAgentReturns403WhenConfigured L73](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L73) · [rateLimitedRequestReturns429AndRetryAfter L83](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L83) · [allowedRequestPassesThroughWithHeaders L96](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L96) · [whitelistPathBypassesAllChecks L109](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L109) · [honeypotPathBansIpAndReturns403 L123](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L123) · [bannedIpIsRejectedBeforeRateLimit L136](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L136) · [FakeGuard L161](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L161) · [isBanned L167](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L167) · [getBanRemainingSeconds L172](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L172) · [recordViolation L177](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L177) · [ban L182](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L182) · [checkRateLimit L187](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L187)

### [backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java)

参与提交 af3426c  
[prefersRealIpSetByNginx L12](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L12) · [fallsBackToFirstValidForwardedFor L22](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L22) · [fallsBackToRemoteAddr L31](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L31) · [ignoresSpoofedHeadersFromPublicClient L39](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L39) · [returnsUnknownWhenNothingIsValid L49](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L49) · [normalizesIpv6LoopbackToIpv4 L57](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L57) · [normalizesCompressedIpv6Loopback L65](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L65) · [unwrapsIpv4MappedIpv6 L73](../backend/src/test/java/com/edu/aitutor/util/ClientIpUtilTest.java#L73)

### [docker-compose.demo.yml](../docker-compose.demo.yml)

参与提交 df80fb3, 4cd5501, bf257c4, f89910b  
从文件首行查看配置、定义或说明。

### [docs/api-docs/大学生辅助学习AI数字人系统API接口文档 (1).md](../docs/api-docs/大学生辅助学习AI数字人系统API接口文档%20(1).md)

参与提交 df80fb3, f89910b, af3426c  
从文件首行查看配置、定义或说明。

### [docs/homework-acceptance.md](../docs/homework-acceptance.md)

参与提交 df80fb3, bf257c4  
从文件首行查看配置、定义或说明。

### [docs/security/反爬虫代码标注.md](../docs/security/反爬虫代码标注.md)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [docs/security/反爬虫设计与检验.md](../docs/security/反爬虫设计与检验.md)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [docs/sql/ai_tutor.sql](../docs/sql/ai_tutor.sql)

参与提交 bf257c4  
[sys_user L26](../docs/sql/ai_tutor.sql#L26) · [student_profile L52](../docs/sql/ai_tutor.sql#L52) · [teacher_profile L75](../docs/sql/ai_tutor.sql#L75) · [class_info L94](../docs/sql/ai_tutor.sql#L94) · [class_member L113](../docs/sql/ai_tutor.sql#L113) · [course_catalog L131](../docs/sql/ai_tutor.sql#L131) · [course L151](../docs/sql/ai_tutor.sql#L151) · [chapter L173](../docs/sql/ai_tutor.sql#L173) · [knowledge_point L192](../docs/sql/ai_tutor.sql#L192) · [knowledge_document L220](../docs/sql/ai_tutor.sql#L220) · [knowledge_chunk L248](../docs/sql/ai_tutor.sql#L248) · [avatar_config L274](../docs/sql/ai_tutor.sql#L274) · [chat_session L294](../docs/sql/ai_tutor.sql#L294) · [chat_message L322](../docs/sql/ai_tutor.sql#L322) · [question L342](../docs/sql/ai_tutor.sql#L342) · [homework L375](../docs/sql/ai_tutor.sql#L375) · [homework_question L404](../docs/sql/ai_tutor.sql#L404) · [homework_submission L424](../docs/sql/ai_tutor.sql#L424) · [answer_record L453](../docs/sql/ai_tutor.sql#L453) · [wrong_question L485](../docs/sql/ai_tutor.sql#L485) · [study_plan L514](../docs/sql/ai_tutor.sql#L514) · [review_reminder L540](../docs/sql/ai_tutor.sql#L540) · [courseware L565](../docs/sql/ai_tutor.sql#L565) · [exam_paper L593](../docs/sql/ai_tutor.sql#L593) · [study_stat_daily L618](../docs/sql/ai_tutor.sql#L618) · [knowledge_mastery L644](../docs/sql/ai_tutor.sql#L644) · [growth_report L672](../docs/sql/ai_tutor.sql#L672) · [notification L695](../docs/sql/ai_tutor.sql#L695) · [login_whitelist L722](../docs/sql/ai_tutor.sql#L722) · [auth_login_log L743](../docs/sql/ai_tutor.sql#L743) · [private_conversation L773](../docs/sql/ai_tutor.sql#L773)

### [docs/sql/demo/custom-courses.sql](../docs/sql/demo/custom-courses.sql)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [docs/sql/demo/exam-papers.sql](../docs/sql/demo/exam-papers.sql)

参与提交 712e5a1  
从文件首行查看配置、定义或说明。

### [docs/sql/demo/shared-bank-questions.sql](../docs/sql/demo/shared-bank-questions.sql)

参与提交 bf257c4  
从文件首行查看配置、定义或说明。

### [docs/sql/v1.10_custom_course.sql](../docs/sql/v1.10_custom_course.sql)

参与提交 f89910b  
[teacher_custom_course L4](../docs/sql/v1.10_custom_course.sql#L4)

### [docs/sql/v1.11_custom_course_discovery.sql](../docs/sql/v1.11_custom_course_discovery.sql)

参与提交 f89910b  
[student_custom_course_action L14](../docs/sql/v1.11_custom_course_discovery.sql#L14)

### [docs/sql/v1.12_course_recommendation_events.sql](../docs/sql/v1.12_course_recommendation_events.sql)

参与提交 f89910b  
从文件首行查看配置、定义或说明。

### [docs/sql/v2.4_shared_question_bank.sql](../docs/sql/v2.4_shared_question_bank.sql)

参与提交 bf257c4  
从文件首行查看配置、定义或说明。

### [docs/sql/v2.5_catalog_teacher.sql](../docs/sql/v2.5_catalog_teacher.sql)

参与提交 df80fb3  
[course_catalog_teacher L3](../docs/sql/v2.5_catalog_teacher.sql#L3)

### [docs/sql/v2.7_catalog_teacher.sql](../docs/sql/v2.7_catalog_teacher.sql)

参与提交 4cd5501  
[course_catalog_teacher L3](../docs/sql/v2.7_catalog_teacher.sql#L3)

### [docs/五人模块分工与验收计划.md](../docs/五人模块分工与验收计划.md)

参与提交 df80fb3  
从文件首行查看配置、定义或说明。

### [frontend/public/robots.txt](../frontend/public/robots.txt)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [frontend/src/api/aiChatApi.js](../frontend/src/api/aiChatApi.js)

参与提交 df80fb3  
[getAvatarConfig L12](../frontend/src/api/aiChatApi.js#L12) · [updateAvatarConfig L17](../frontend/src/api/aiChatApi.js#L17) · [getGreeting L22](../frontend/src/api/aiChatApi.js#L22) · [createSession L29](../frontend/src/api/aiChatApi.js#L29) · [listSessions L34](../frontend/src/api/aiChatApi.js#L34) · [getSessionDetail L39](../frontend/src/api/aiChatApi.js#L39) · [submitFeedback L44](../frontend/src/api/aiChatApi.js#L44) · [closeSession L49](../frontend/src/api/aiChatApi.js#L49) · [listCourses L54](../frontend/src/api/aiChatApi.js#L54) · [deleteSession L63](../frontend/src/api/aiChatApi.js#L63) · [switchSessionCourseKb L73](../frontend/src/api/aiChatApi.js#L73)

### [frontend/src/api/v1/courses.js](../frontend/src/api/v1/courses.js)

参与提交 f89910b  
[courseRequest L3](../frontend/src/api/v1/courses.js#L3) · [getCourseRecommendations L13](../frontend/src/api/v1/courses.js#L13) · [searchPublishedCourses L16](../frontend/src/api/v1/courses.js#L16) · [searchPublishedCoursesCursor L19](../frontend/src/api/v1/courses.js#L19) · [closePublishedCourseSearchCursor L22](../frontend/src/api/v1/courses.js#L22) · [searchKeywordRankDemo L25](../frontend/src/api/v1/courses.js#L25) · [suggestPublishedCourses L28](../frontend/src/api/v1/courses.js#L28) · [discoverCustomCourses L31](../frontend/src/api/v1/courses.js#L31) · [getPublishedCourse L34](../frontend/src/api/v1/courses.js#L34) · [listSelectedCourses L36](../frontend/src/api/v1/courses.js#L36) · [setCourseReaction L38](../frontend/src/api/v1/courses.js#L38) · [listCustomCourses L41](../frontend/src/api/v1/courses.js#L41) · [createCustomCourse L43](../frontend/src/api/v1/courses.js#L43) · [updateCustomCourse L45](../frontend/src/api/v1/courses.js#L45) · [setCoursePublication L48](../frontend/src/api/v1/courses.js#L48) · [listCustomCourseClasses L51](../frontend/src/api/v1/courses.js#L51) · [createCustomCourseClass L54](../frontend/src/api/v1/courses.js#L54)

### [frontend/src/api/v1/enrollment.js](../frontend/src/api/v1/enrollment.js)

参与提交 4cd5501  
[enrollmentRequest L3](../frontend/src/api/v1/enrollment.js#L3) · [listColleges L9](../frontend/src/api/v1/enrollment.js#L9) · [listCatalogTeachers L10](../frontend/src/api/v1/enrollment.js#L10) · [setCatalogTeachers L11](../frontend/src/api/v1/enrollment.js#L11) · [listTeachingCourses L14](../frontend/src/api/v1/enrollment.js#L14) · [listCourseTemplates L15](../frontend/src/api/v1/enrollment.js#L15) · [listAdminClasses L16](../frontend/src/api/v1/enrollment.js#L16) · [listCourseCatalog L17](../frontend/src/api/v1/enrollment.js#L17) · [listAdminCourses L18](../frontend/src/api/v1/enrollment.js#L18) · [createClass L19](../frontend/src/api/v1/enrollment.js#L19) · [createCourseCatalog L20](../frontend/src/api/v1/enrollment.js#L20) · [createCourseOffering L21](../frontend/src/api/v1/enrollment.js#L21) · [deleteClass L22](../frontend/src/api/v1/enrollment.js#L22) · [deleteCourse L23](../frontend/src/api/v1/enrollment.js#L23) · [assignCourse L24](../frontend/src/api/v1/enrollment.js#L24) · [findAccounts L27](../frontend/src/api/v1/enrollment.js#L27) · [listClassStudents L30](../frontend/src/api/v1/enrollment.js#L30) · [assignStudents L31](../frontend/src/api/v1/enrollment.js#L31) · [listStudentClasses L34](../frontend/src/api/v1/enrollment.js#L34) · [requestJoin L35](../frontend/src/api/v1/enrollment.js#L35) · [joinClassByCode L38](../frontend/src/api/v1/enrollment.js#L38) · [listTeacherClasses L41](../frontend/src/api/v1/enrollment.js#L41) · [listTeacherClassStudents L42](../frontend/src/api/v1/enrollment.js#L42) · [getPendingSummary L43](../frontend/src/api/v1/enrollment.js#L43) · [listPendingApplications L44](../frontend/src/api/v1/enrollment.js#L44) · [reviewApplication L45](../frontend/src/api/v1/enrollment.js#L45) · [enrollmentError L49](../frontend/src/api/v1/enrollment.js#L49)

### [frontend/src/api/v1/examPapers.js](../frontend/src/api/v1/examPapers.js)

参与提交 712e5a1  
[listExamPapers L5](../frontend/src/api/v1/examPapers.js#L5) · [listExamCourses L6](../frontend/src/api/v1/examPapers.js#L6) · [getExamPaper L7](../frontend/src/api/v1/examPapers.js#L7)

### [frontend/src/api/v1/homework.js](../frontend/src/api/v1/homework.js)

参与提交 df80fb3, bf257c4  
[listStudentHomework L3](../frontend/src/api/v1/homework.js#L3) · [getStudentHomework L12](../frontend/src/api/v1/homework.js#L12) · [startHomework L13](../frontend/src/api/v1/homework.js#L13) · [saveHomeworkAnswer L14](../frontend/src/api/v1/homework.js#L14) · [submitHomework L15](../frontend/src/api/v1/homework.js#L15) · [getTeacherCourses L16](../frontend/src/api/v1/homework.js#L16) · [listTeacherHomework L17](../frontend/src/api/v1/homework.js#L17) · [getTeacherHomework L18](../frontend/src/api/v1/homework.js#L18) · [publishHomework L19](../frontend/src/api/v1/homework.js#L19) · [updateHomework L20](../frontend/src/api/v1/homework.js#L20) · [archiveHomework L21](../frontend/src/api/v1/homework.js#L21) · [getHomeworkStats L22](../frontend/src/api/v1/homework.js#L22) · [listHomeworkSubmissions L23](../frontend/src/api/v1/homework.js#L23) · [getHomeworkReview L24](../frontend/src/api/v1/homework.js#L24) · [gradeHomework L25](../frontend/src/api/v1/homework.js#L25) · [listBankQuestions L26](../frontend/src/api/v1/homework.js#L26) · [listQuestionBankCourses L27](../frontend/src/api/v1/homework.js#L27) · [createBankQuestion L28](../frontend/src/api/v1/homework.js#L28) · [editBankQuestion L31](../frontend/src/api/v1/homework.js#L31) · [removeBankQuestion L32](../frontend/src/api/v1/homework.js#L32) · [importBankQuestions L33](../frontend/src/api/v1/homework.js#L33) · [listSharedQuestionCategories L34](../frontend/src/api/v1/homework.js#L34) · [listSharedQuestions L35](../frontend/src/api/v1/homework.js#L35) · [copySharedQuestions L36](../frontend/src/api/v1/homework.js#L36) · [getWrongBook L37](../frontend/src/api/v1/homework.js#L37) · [getWrongStats L38](../frontend/src/api/v1/homework.js#L38) · [getWrongTopics L39](../frontend/src/api/v1/homework.js#L39) · [retryQuestion L40](../frontend/src/api/v1/homework.js#L40) · [similarQuestions L41](../frontend/src/api/v1/homework.js#L41) · [submitPractice L42](../frontend/src/api/v1/homework.js#L42) · [setWrongMastery L43](../frontend/src/api/v1/homework.js#L43)

### [frontend/src/components/CourseFields.vue](../frontend/src/components/CourseFields.vue)

参与提交 4cd5501  
[credits L31](../frontend/src/components/CourseFields.vue#L31) · [values L32](../frontend/src/components/CourseFields.vue#L32) · [fill L37](../frontend/src/components/CourseFields.vue#L37) · [item L38](../frontend/src/components/CourseFields.vue#L38)

### [frontend/src/components/EnrollmentAccountSelect.vue](../frontend/src/components/EnrollmentAccountSelect.vue)

参与提交 4cd5501  
[options L26](../frontend/src/components/EnrollmentAccountSelect.vue#L26) · [search L31](../frontend/src/components/EnrollmentAccountSelect.vue#L31)

### [frontend/src/components/EnrollmentWorkspace.vue](../frontend/src/components/EnrollmentWorkspace.vue)

参与提交 539d8e3  
从文件首行查看配置、定义或说明。

### [frontend/src/components/RoleConsole.vue](../frontend/src/components/RoleConsole.vue)

参与提交 539d8e3, df80fb3, 4cd5501, f89910b  
[meta L195](../frontend/src/components/RoleConsole.vue#L195) · [groups L196](../frontend/src/components/RoleConsole.vue#L196) · [AdminDashboard L198](../frontend/src/components/RoleConsole.vue#L198) · [showDashboard L199](../frontend/src/components/RoleConsole.vue#L199) · [current L205](../frontend/src/components/RoleConsole.vue#L205) · [TeachingSetup L206](../frontend/src/components/RoleConsole.vue#L206) · [showTeachingSetup L207](../frontend/src/components/RoleConsole.vue#L207) · [PreviewReview L210](../frontend/src/components/RoleConsole.vue#L210) · [showPreviewView L211](../frontend/src/components/RoleConsole.vue#L211) · [MyCourses L214](../frontend/src/components/RoleConsole.vue#L214) · [showMyCourses L215](../frontend/src/components/RoleConsole.vue#L215) · [username L220](../frontend/src/components/RoleConsole.vue#L220) · [initial L221](../frontend/src/components/RoleConsole.vue#L221) · [selectGroup L232](../frontend/src/components/RoleConsole.vue#L232) · [loadNoticeUnread L242](../frontend/src/components/RoleConsole.vue#L242) · [openNotice L251](../frontend/src/components/RoleConsole.vue#L251) · [goEntry L275](../frontend/src/components/RoleConsole.vue#L275) · [open L286](../frontend/src/components/RoleConsole.vue#L286) · [handleLogout L302](../frontend/src/components/RoleConsole.vue#L302)

### [frontend/src/composables/useDashboardSocket.js](../frontend/src/composables/useDashboardSocket.js)

关联代码 · 未计入个人提交  
[useDashboardSocket L11](../frontend/src/composables/useDashboardSocket.js#L11) · [buildUrl L21](../frontend/src/composables/useDashboardSocket.js#L21) · [notifyFallback L27](../frontend/src/composables/useDashboardSocket.js#L27) · [connect L34](../frontend/src/composables/useDashboardSocket.js#L34) · [scheduleReconnect L81](../frontend/src/composables/useDashboardSocket.js#L81) · [close L89](../frontend/src/composables/useDashboardSocket.js#L89)

### [frontend/src/config/menus.js](../frontend/src/config/menus.js)

参与提交 539d8e3, df80fb3, 4cd5501, bf257c4, 712e5a1, f89910b  
从文件首行查看配置、定义或说明。

### [frontend/src/router/index.js](../frontend/src/router/index.js)

参与提交 539d8e3, c9f2043, df80fb3, 712e5a1, f89910b  
[homePath L271](../frontend/src/router/index.js#L271) · [allowed L306](../frontend/src/router/index.js#L306)

### [frontend/src/utils/consoleNav.js](../frontend/src/utils/consoleNav.js)

参与提交 df80fb3  
[normalizeRole L35](../frontend/src/utils/consoleNav.js#L35) · [validGroup L46](../frontend/src/utils/consoleNav.js#L46) · [consoleEntry L64](../frontend/src/utils/consoleNav.js#L64) · [backToConsole L81](../frontend/src/utils/consoleNav.js#L81) · [studentCoursesBack L93](../frontend/src/utils/consoleNav.js#L93)

### [frontend/src/utils/request.js](../frontend/src/utils/request.js)

参与提交 af3426c  
[flushQueue L17](../frontend/src/utils/request.js#L17) · [getUserStore L23](../frontend/src/utils/request.js#L23) · [forceLogout L29](../frontend/src/utils/request.js#L29)

### [frontend/src/utils/track.js](../frontend/src/utils/track.js)

参与提交 f89910b  
[sessionId L22](../frontend/src/utils/track.js#L22) · [hex L26](../frontend/src/utils/track.js#L26) · [getTrackingUser L33](../frontend/src/utils/track.js#L33) · [track L47](../frontend/src/utils/track.js#L47) · [flushTracking L65](../frontend/src/utils/track.js#L65) · [drainTracking L73](../frontend/src/utils/track.js#L73) · [batch L76](../frontend/src/utils/track.js#L76) · [result L79](../frontend/src/utils/track.js#L79) · [retry L83](../frontend/src/utils/track.js#L83)

### [frontend/src/views/admin/TeachingSetup.vue](../frontend/src/views/admin/TeachingSetup.vue)

参与提交 539d8e3, 4cd5501  
[activeClasses L206](../frontend/src/views/admin/TeachingSetup.vue#L206) · [activeCatalog L207](../frontend/src/views/admin/TeachingSetup.vue#L207) · [courseTemplates L208](../frontend/src/views/admin/TeachingSetup.vue#L208) · [teachersFor L231](../frontend/src/views/admin/TeachingSetup.vue#L231) · [byCollege L232](../frontend/src/views/admin/TeachingSetup.vue#L232) · [fillTemplate L233](../frontend/src/views/admin/TeachingSetup.vue#L233) · [hasCourseAssignment L239](../frontend/src/views/admin/TeachingSetup.vue#L239) · [formTitle L240](../frontend/src/views/admin/TeachingSetup.vue#L240) · [load L253](../frontend/src/views/admin/TeachingSetup.vue#L253) · [failed L266](../frontend/src/views/admin/TeachingSetup.vue#L266) · [remove L271](../frontend/src/views/admin/TeachingSetup.vue#L271) · [openForm L310](../frontend/src/views/admin/TeachingSetup.vue#L310) · [closeWhenIdle L333](../frontend/src/views/admin/TeachingSetup.vue#L333) · [saveForm L337](../frontend/src/views/admin/TeachingSetup.vue#L337) · [openRoster L391](../frontend/src/views/admin/TeachingSetup.vue#L391) · [loadRoster L400](../frontend/src/views/admin/TeachingSetup.vue#L400) · [saveStudents L413](../frontend/src/views/admin/TeachingSetup.vue#L413)

### [frontend/src/views/admin/dashboard/components/EChart.vue](../frontend/src/views/admin/dashboard/components/EChart.vue)

关联代码 · 未计入个人提交  
[render L19](../frontend/src/views/admin/dashboard/components/EChart.vue#L19)

### [frontend/src/views/admin/dashboard/index.vue](../frontend/src/views/admin/dashboard/index.vue)

参与提交 539d8e3  
[emptyOverview L149](../frontend/src/views/admin/dashboard/index.vue#L149) · [metrics L172](../frontend/src/views/admin/dashboard/index.vue#L172) · [trendOption L204](../frontend/src/views/admin/dashboard/index.vue#L204) · [rankOption L269](../frontend/src/views/admin/dashboard/index.vue#L269) · [loadSnapshot L300](../frontend/src/views/admin/dashboard/index.vue#L300) · [startPolling L340](../frontend/src/views/admin/dashboard/index.vue#L340) · [stopPolling L345](../frontend/src/views/admin/dashboard/index.vue#L345) · [toggleFullscreen L376](../frontend/src/views/admin/dashboard/index.vue#L376)

### [frontend/src/views/ai-chat/index.vue](../frontend/src/views/ai-chat/index.vue)

参与提交 df80fb3  
[homePath L302](../frontend/src/views/ai-chat/index.vue#L302) · [backTarget L309](../frontend/src/views/ai-chat/index.vue#L309) · [personaEntry L316](../frontend/src/views/ai-chat/index.vue#L316) · [sceneLabel L359](../frontend/src/views/ai-chat/index.vue#L359) · [currentSession L386](../frontend/src/views/ai-chat/index.vue#L386) · [handleDeleteSession L399](../frontend/src/views/ai-chat/index.vue#L399) · [currentCourse L442](../frontend/src/views/ai-chat/index.vue#L442) · [currentCourseKey L447](../frontend/src/views/ai-chat/index.vue#L447) · [kbAttached L448](../frontend/src/views/ai-chat/index.vue#L448) · [handleSwitchCourse L455](../frontend/src/views/ai-chat/index.vue#L455) · [idx L467](../frontend/src/views/ai-chat/index.vue#L467) · [avatarEmoji L492](../frontend/src/views/ai-chat/index.vue#L492) · [avatarImage L502](../frontend/src/views/ai-chat/index.vue#L502) · [playEmotion L519](../frontend/src/views/ai-chat/index.vue#L519) · [escapeHtml L533](../frontend/src/views/ai-chat/index.vue#L533) · [renderContent L545](../frontend/src/views/ai-chat/index.vue#L545) · [countBySource L550](../frontend/src/views/ai-chat/index.vue#L550) · [formatTime L555](../frontend/src/views/ai-chat/index.vue#L555) · [scrollToBottom L566](../frontend/src/views/ai-chat/index.vue#L566) · [loadAvatar L573](../frontend/src/views/ai-chat/index.vue#L573) · [loadSessions L592](../frontend/src/views/ai-chat/index.vue#L592) · [courseLabel L608](../frontend/src/views/ai-chat/index.vue#L608) · [loadCourses L613](../frontend/src/views/ai-chat/index.vue#L613) · [handleCreateSession L630](../frontend/src/views/ai-chat/index.vue#L630) · [createAndSwitch L639](../frontend/src/views/ai-chat/index.vue#L639) · [res L642](../frontend/src/views/ai-chat/index.vue#L642) · [submitCreateSession L657](../frontend/src/views/ai-chat/index.vue#L657) · [course L660](../frontend/src/views/ai-chat/index.vue#L660) · [quickAsk L677](../frontend/src/views/ai-chat/index.vue#L677) · [switchSession L699](../frontend/src/views/ai-chat/index.vue#L699) · [handleQuickAsk L723](../frontend/src/views/ai-chat/index.vue#L723) · [handleKeydown L739](../frontend/src/views/ai-chat/index.vue#L739) · [handleSend L746](../frontend/src/views/ai-chat/index.vue#L746) · [refreshCurrentMessages L835](../frontend/src/views/ai-chat/index.vue#L835) · [handleStop L848](../frontend/src/views/ai-chat/index.vue#L848) · [handleRetry L852](../frontend/src/views/ai-chat/index.vue#L852) · [handleFeedback L860](../frontend/src/views/ai-chat/index.vue#L860)

### [frontend/src/views/homework/AnswerField.vue](../frontend/src/views/homework/AnswerField.vue)

参与提交 bf257c4, 712e5a1  
[isChoiceQuestion L33](../frontend/src/views/homework/AnswerField.vue#L33) · [choices L34](../frontend/src/views/homework/AnswerField.vue#L34) · [selected L37](../frontend/src/views/homework/AnswerField.vue#L37)

### [frontend/src/views/homework/CourseFilter.vue](../frontend/src/views/homework/CourseFilter.vue)

参与提交 539d8e3  
[selectCourse L24](../frontend/src/views/homework/CourseFilter.vue#L24) · [loadCourses L28](../frontend/src/views/homework/CourseFilter.vue#L28)

### [frontend/src/views/homework/ExamPaperDetail.vue](../frontend/src/views/homework/ExamPaperDetail.vue)

参与提交 712e5a1  
[canList L55](../frontend/src/views/homework/ExamPaperDetail.vue#L55) · [analysisHref L61](../frontend/src/views/homework/ExamPaperDetail.vue#L61) · [loadPaper L71](../frontend/src/views/homework/ExamPaperDetail.vue#L71)

### [frontend/src/views/homework/ExamPapers.vue](../frontend/src/views/homework/ExamPapers.vue)

参与提交 539d8e3, 712e5a1  
[canView L84](../frontend/src/views/homework/ExamPapers.vue#L84) · [page L85](../frontend/src/views/homework/ExamPapers.vue#L85) · [hasFilters L86](../frontend/src/views/homework/ExamPapers.vue#L86) · [loadPapers L98](../frontend/src/views/homework/ExamPapers.vue#L98) · [loadCourses L121](../frontend/src/views/homework/ExamPapers.vue#L121) · [applyFilters L133](../frontend/src/views/homework/ExamPapers.vue#L133) · [clearFilters L141](../frontend/src/views/homework/ExamPapers.vue#L141) · [goToPage L146](../frontend/src/views/homework/ExamPapers.vue#L146)

### [frontend/src/views/homework/PracticeDialog.vue](../frontend/src/views/homework/PracticeDialog.vue)

参与提交 df80fb3  
[item L44](../frontend/src/views/homework/PracticeDialog.vue#L44) · [next L50](../frontend/src/views/homework/PracticeDialog.vue#L50) · [open L57](../frontend/src/views/homework/PracticeDialog.vue#L57) · [submit L76](../frontend/src/views/homework/PracticeDialog.vue#L76)

### [frontend/src/views/homework/StudentHomeworkDetail.vue](../frontend/src/views/homework/StudentHomeworkDetail.vue)

参与提交 bf257c4  
[canSubmit L107](../frontend/src/views/homework/StudentHomeworkDetail.vue#L107) · [started L108](../frontend/src/views/homework/StudentHomeworkDetail.vue#L108) · [completed L109](../frontend/src/views/homework/StudentHomeworkDetail.vue#L109) · [working L110](../frontend/src/views/homework/StudentHomeworkDetail.vue#L110) · [answeredCount L111](../frontend/src/views/homework/StudentHomeworkDetail.vue#L111) · [goBack L113](../frontend/src/views/homework/StudentHomeworkDetail.vue#L113) · [load L121](../frontend/src/views/homework/StudentHomeworkDetail.vue#L121) · [act L134](../frontend/src/views/homework/StudentHomeworkDetail.vue#L134) · [start L146](../frontend/src/views/homework/StudentHomeworkDetail.vue#L146) · [saveDraft L152](../frontend/src/views/homework/StudentHomeworkDetail.vue#L152) · [confirmSubmit L165](../frontend/src/views/homework/StudentHomeworkDetail.vue#L165) · [answers L174](../frontend/src/views/homework/StudentHomeworkDetail.vue#L174)

### [frontend/src/views/homework/WrongBook.vue](../frontend/src/views/homework/WrongBook.vue)

参与提交 539d8e3, df80fb3, bf257c4  
[canUpdate L74](../frontend/src/views/homework/WrongBook.vue#L74) · [visibleTopics L84](../frontend/src/views/homework/WrongBook.vue#L84) · [changeCourse L88](../frontend/src/views/homework/WrongBook.vue#L88) · [load L102](../frontend/src/views/homework/WrongBook.vue#L102) · [changeFilter L129](../frontend/src/views/homework/WrongBook.vue#L129) · [changeMastery L134](../frontend/src/views/homework/WrongBook.vue#L134)

### [frontend/src/views/homework/index.vue](../frontend/src/views/homework/index.vue)

参与提交 539d8e3  
[pageCount L113](../frontend/src/views/homework/index.vue#L113) · [canView L117](../frontend/src/views/homework/index.vue#L117) · [formatDeadline L120](../frontend/src/views/homework/index.vue#L120) · [changeCourse L124](../frontend/src/views/homework/index.vue#L124) · [loadHomework L129](../frontend/src/views/homework/index.vue#L129) · [goToPage L162](../frontend/src/views/homework/index.vue#L162) · [applyFilters L167](../frontend/src/views/homework/index.vue#L167)

### [frontend/src/views/homework/shared.js](../frontend/src/views/homework/shared.js)

参与提交 712e5a1  
[questionChoices L12](../frontend/src/views/homework/shared.js#L12) · [formatTime L28](../frontend/src/views/homework/shared.js#L28) · [homeworkData L32](../frontend/src/views/homework/shared.js#L32)

### [frontend/src/views/login.vue](../frontend/src/views/login.vue)

参与提交 f89910b  
[handlePwdLogin L93](../frontend/src/views/login.vue#L93) · [valid L97](../frontend/src/views/login.vue#L97) · [handleSendSms L127](../frontend/src/views/login.vue#L127) · [handleSmsLogin L147](../frontend/src/views/login.vue#L147) · [goHome L163](../frontend/src/views/login.vue#L163) · [routeByRole L168](../frontend/src/views/login.vue#L168)

### [frontend/src/views/quick-ask/index.vue](../frontend/src/views/quick-ask/index.vue)

参与提交 df80fb3  
[backTarget L96](../frontend/src/views/quick-ask/index.vue#L96) · [avatarImage L143](../frontend/src/views/quick-ask/index.vue#L143) · [loadMeta L149](../frontend/src/views/quick-ask/index.vue#L149) · [launch L171](../frontend/src/views/quick-ask/index.vue#L171) · [res L178](../frontend/src/views/quick-ask/index.vue#L178)

### [frontend/src/views/student/Classes.vue](../frontend/src/views/student/Classes.vue)

参与提交 df80fb3, 4cd5501, f89910b  
[applyOnly L77](../frontend/src/views/student/Classes.vue#L77) · [backTarget L110](../frontend/src/views/student/Classes.vue#L110) · [openCourse L112](../frontend/src/views/student/Classes.vue#L112) · [load L122](../frontend/src/views/student/Classes.vue#L122) · [search L143](../frontend/src/views/student/Classes.vue#L143) · [joinByCode L149](../frontend/src/views/student/Classes.vue#L149) · [apply L169](../frontend/src/views/student/Classes.vue#L169) · [searchCustomCourses L184](../frontend/src/views/student/Classes.vue#L184) · [clearCourseSearch L207](../frontend/src/views/student/Classes.vue#L207) · [refreshPending L213](../frontend/src/views/student/Classes.vue#L213)

### [frontend/src/views/student/RecommendedCourses.vue](../frontend/src/views/student/RecommendedCourses.vue)

参与提交 c9f2043, 4cd5501, f89910b  
[collegesOf L155](../frontend/src/views/student/RecommendedCourses.vue#L155) · [byCollege L156](../frontend/src/views/student/RecommendedCourses.vue#L156) · [visibleCourses L157](../frontend/src/views/student/RecommendedCourses.vue#L157) · [visibleSelected L158](../frontend/src/views/student/RecommendedCourses.vue#L158) · [searchPageCount L165](../frontend/src/views/student/RecommendedCourses.vue#L165) · [visibleSearchPages L166](../frontend/src/views/student/RecommendedCourses.vue#L166) · [trackCourse L196](../frontend/src/views/student/RecommendedCourses.vue#L196) · [observeCourses L201](../frontend/src/views/student/RecommendedCourses.vue#L201) · [pauseStay L217](../frontend/src/views/student/RecommendedCourses.vue#L217) · [startStay L223](../frontend/src/views/student/RecommendedCourses.vue#L223) · [finishStay L230](../frontend/src/views/student/RecommendedCourses.vue#L230) · [onVisibilityChange L239](../frontend/src/views/student/RecommendedCourses.vue#L239) · [loadRecommendations L248](../frontend/src/views/student/RecommendedCourses.vue#L248) · [refreshRecommendations L264](../frontend/src/views/student/RecommendedCourses.vue#L264) · [fieldHighlights L269](../frontend/src/views/student/RecommendedCourses.vue#L269) · [searchCourses L273](../frontend/src/views/student/RecommendedCourses.vue#L273) · [loadSearchSuggestions L304](../frontend/src/views/student/RecommendedCourses.vue#L304) · [selectSearchSuggestion L324](../frontend/src/views/student/RecommendedCourses.vue#L324) · [loadSelected L329](../frontend/src/views/student/RecommendedCourses.vue#L329) · [openCourse L343](../frontend/src/views/student/RecommendedCourses.vue#L343) · [react L366](../frontend/src/views/student/RecommendedCourses.vue#L366) · [card L374](../frontend/src/views/student/RecommendedCourses.vue#L374) · [selectShareUrl L386](../frontend/src/views/student/RecommendedCourses.vue#L386) · [recordCopiedLink L391](../frontend/src/views/student/RecommendedCourses.vue#L391) · [shareCourse L395](../frontend/src/views/student/RecommendedCourses.vue#L395)

### [frontend/src/views/student/my-course/MyCourses.vue](../frontend/src/views/student/my-course/MyCourses.vue)

参与提交 df80fb3  
[visibleClasses L370](../frontend/src/views/student/my-course/MyCourses.vue#L370) · [visibleElectives L371](../frontend/src/views/student/my-course/MyCourses.vue#L371) · [saveViewState L380](../frontend/src/views/student/my-course/MyCourses.vue#L380) · [readViewState L393](../frontend/src/views/student/my-course/MyCourses.vue#L393) · [tabs L401](../frontend/src/views/student/my-course/MyCourses.vue#L401) · [visiblePlans L416](../frontend/src/views/student/my-course/MyCourses.vue#L416) · [visibleHomework L417](../frontend/src/views/student/my-course/MyCourses.vue#L417) · [unfinishedPlans L418](../frontend/src/views/student/my-course/MyCourses.vue#L418) · [unsubmittedHomework L419](../frontend/src/views/student/my-course/MyCourses.vue#L419) · [scoredHomework L420](../frontend/src/views/student/my-course/MyCourses.vue#L420) · [planTotals L423](../frontend/src/views/student/my-course/MyCourses.vue#L423) · [total L425](../frontend/src/views/student/my-course/MyCourses.vue#L425) · [finished L426](../frontend/src/views/student/my-course/MyCourses.vue#L426) · [homeworkTotals L431](../frontend/src/views/student/my-course/MyCourses.vue#L431) · [submitted L433](../frontend/src/views/student/my-course/MyCourses.vue#L433) · [unfinishedGroups L438](../frontend/src/views/student/my-course/MyCourses.vue#L438) · [todoChips L449](../frontend/src/views/student/my-course/MyCourses.vue#L449) · [countByType L450](../frontend/src/views/student/my-course/MyCourses.vue#L450) · [visibleUnfinishedGroups L460](../frontend/src/views/student/my-course/MyCourses.vue#L460) · [openPlanDetail L465](../frontend/src/views/student/my-course/MyCourses.vue#L465) · [openHomeworkDetail L470](../frontend/src/views/student/my-course/MyCourses.vue#L470) · [planPercent L475](../frontend/src/views/student/my-course/MyCourses.vue#L475) · [formatMinutes L481](../frontend/src/views/student/my-course/MyCourses.vue#L481) · [formatTime L489](../frontend/src/views/student/my-course/MyCourses.vue#L489) · [coverClass L494](../frontend/src/views/student/my-course/MyCourses.vue#L494) · [planTypeLabel L500](../frontend/src/views/student/my-course/MyCourses.vue#L500) · [planStatusLabel L504](../frontend/src/views/student/my-course/MyCourses.vue#L504) · [homeworkLabel L508](../frontend/src/views/student/my-course/MyCourses.vue#L508) · [homeworkTagClass L512](../frontend/src/views/student/my-course/MyCourses.vue#L512) · [masteryLabel L516](../frontend/src/views/student/my-course/MyCourses.vue#L516) · [masteryTagClass L523](../frontend/src/views/student/my-course/MyCourses.vue#L523) · [loadCourses L530](../frontend/src/views/student/my-course/MyCourses.vue#L530) · [openCourse L541](../frontend/src/views/student/my-course/MyCourses.vue#L541) · [backToList L565](../frontend/src/views/student/my-course/MyCourses.vue#L565)

### [frontend/src/views/teacher/ClassJoinRequests.vue](../frontend/src/views/teacher/ClassJoinRequests.vue)

参与提交 539d8e3  
[load L49](../frontend/src/views/teacher/ClassJoinRequests.vue#L49) · [review L70](../frontend/src/views/teacher/ClassJoinRequests.vue#L70)

### [frontend/src/views/teacher/CustomCourses.vue](../frontend/src/views/teacher/CustomCourses.vue)

参与提交 4cd5501, f89910b  
[fillTemplate L107](../frontend/src/views/teacher/CustomCourses.vue#L107) · [blankForm L112](../frontend/src/views/teacher/CustomCourses.vue#L112) · [loadCourses L124](../frontend/src/views/teacher/CustomCourses.vue#L124) · [openCreate L136](../frontend/src/views/teacher/CustomCourses.vue#L136) · [openEdit L144](../frontend/src/views/teacher/CustomCourses.vue#L144) · [handleRowClick L157](../frontend/src/views/teacher/CustomCourses.vue#L157) · [goKnowledge L161](../frontend/src/views/teacher/CustomCourses.vue#L161) · [goDetail L168](../frontend/src/views/teacher/CustomCourses.vue#L168) · [togglePublication L172](../frontend/src/views/teacher/CustomCourses.vue#L172) · [copyCourseCode L188](../frontend/src/views/teacher/CustomCourses.vue#L188) · [newRequestId L198](../frontend/src/views/teacher/CustomCourses.vue#L198) · [hex L203](../frontend/src/views/teacher/CustomCourses.vue#L203) · [save L207](../frontend/src/views/teacher/CustomCourses.vue#L207)

### [frontend/src/views/teacher/analytics/index.vue](../frontend/src/views/teacher/analytics/index.vue)

参与提交 c9f2043  
[fmt L152](../frontend/src/views/teacher/analytics/index.vue#L152) · [dashCards L154](../frontend/src/views/teacher/analytics/index.vue#L154) · [classCards L161](../frontend/src/views/teacher/analytics/index.vue#L161) · [profileCards L168](../frontend/src/views/teacher/analytics/index.vue#L168) · [bucketOption L179](../frontend/src/views/teacher/analytics/index.vue#L179) · [loadDashboard L190](../frontend/src/views/teacher/analytics/index.vue#L190) · [openClass L204](../frontend/src/views/teacher/analytics/index.vue#L204) · [loadClass L210](../frontend/src/views/teacher/analytics/index.vue#L210) · [loadStudent L220](../frontend/src/views/teacher/analytics/index.vue#L220) · [openStudent L231](../frontend/src/views/teacher/analytics/index.vue#L231)

### [frontend/src/views/teacher/homework/QuestionBank.vue](../frontend/src/views/teacher/homework/QuestionBank.vue)

参与提交 bf257c4  
[canEdit L125](../frontend/src/views/teacher/homework/QuestionBank.vue#L125) · [activeCourse L128](../frontend/src/views/teacher/homework/QuestionBank.vue#L128) · [courseId L129](../frontend/src/views/teacher/homework/QuestionBank.vue#L129) · [activeCourseName L130](../frontend/src/views/teacher/homework/QuestionBank.vue#L130) · [customCourse L131](../frontend/src/views/teacher/homework/QuestionBank.vue#L131) · [answerHint L155](../frontend/src/views/teacher/homework/QuestionBank.vue#L155) · [load L158](../frontend/src/views/teacher/homework/QuestionBank.vue#L158) · [changeCourse L184](../frontend/src/views/teacher/homework/QuestionBank.vue#L184) · [reloadFirstPage L190](../frontend/src/views/teacher/homework/QuestionBank.vue#L190) · [openEditor L195](../frontend/src/views/teacher/homework/QuestionBank.vue#L195) · [resetAnswer L215](../frontend/src/views/teacher/homework/QuestionBank.vue#L215) · [addOption L221](../frontend/src/views/teacher/homework/QuestionBank.vue#L221) · [key L222](../frontend/src/views/teacher/homework/QuestionBank.vue#L222) · [removeOption L228](../frontend/src/views/teacher/homework/QuestionBank.vue#L228) · [choiceFields L234](../frontend/src/views/teacher/homework/QuestionBank.vue#L234) · [entries L235](../frontend/src/views/teacher/homework/QuestionBank.vue#L235) · [save L243](../frontend/src/views/teacher/homework/QuestionBank.vue#L243) · [remove L262](../frontend/src/views/teacher/homework/QuestionBank.vue#L262) · [openImport L277](../frontend/src/views/teacher/homework/QuestionBank.vue#L277) · [importQuestions L284](../frontend/src/views/teacher/homework/QuestionBank.vue#L284)

### [frontend/src/views/teacher/homework/SharedQuestionPicker.vue](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue)

参与提交 bf257c4  
[open L70](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue#L70) · [search L84](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue#L84) · [load L89](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue#L89) · [copy L109](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue#L109)

### [frontend/src/views/teacher/homework/Submissions.vue](../frontend/src/views/teacher/homework/Submissions.vue)

参与提交 539d8e3, df80fb3  
[goBack L127](../frontend/src/views/teacher/homework/Submissions.vue#L127) · [changeStatus L133](../frontend/src/views/teacher/homework/Submissions.vue#L133) · [canGrade L140](../frontend/src/views/teacher/homework/Submissions.vue#L140) · [graded L147](../frontend/src/views/teacher/homework/Submissions.vue#L147) · [loadRows L161](../frontend/src/views/teacher/homework/Submissions.vue#L161) · [loadStats L176](../frontend/src/views/teacher/homework/Submissions.vue#L176) · [questionLabel L184](../frontend/src/views/teacher/homework/Submissions.vue#L184) · [question L185](../frontend/src/views/teacher/homework/Submissions.vue#L185) · [openReview L189](../frontend/src/views/teacher/homework/Submissions.vue#L189) · [saveGrade L208](../frontend/src/views/teacher/homework/Submissions.vue#L208)

### [frontend/src/views/teacher/homework/TeacherHomeworkForm.vue](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue)

参与提交 bf257c4  
[canReadBank L113](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L113) · [locked L114](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L114) · [chosen L129](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L129) · [maxScore L135](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L135) · [selectedIds L136](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L136) · [courseLabel L147](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L147) · [loadBank L151](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L151) · [changeCourse L170](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L170) · [select L177](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L177) · [missingOptions L182](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L182) · [setQuestionScore L186](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L186) · [move L195](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L195) · [save L200](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L200)

### [frontend/src/views/teacher/homework/index.vue](../frontend/src/views/teacher/homework/index.vue)

参与提交 539d8e3  
[can L88](../frontend/src/views/teacher/homework/index.vue#L88) · [resetPage L96](../frontend/src/views/teacher/homework/index.vue#L96) · [load L112](../frontend/src/views/teacher/homework/index.vue#L112) · [openEditor L140](../frontend/src/views/teacher/homework/index.vue#L140) · [archive L162](../frontend/src/views/teacher/homework/index.vue#L162) · [saved L177](../frontend/src/views/teacher/homework/index.vue#L177)

### [frontend/src/views/teacher/index.vue](../frontend/src/views/teacher/index.vue)

参与提交 4cd5501, f89910b  
[publish L67](../frontend/src/views/teacher/index.vue#L67)

### [nginx/nginx.conf](../nginx/nginx.conf)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [scripts/anti-crawler-check.ps1](../scripts/anti-crawler-check.ps1)

参与提交 af3426c  
从文件首行查看配置、定义或说明。

### [scripts/member-c-phase1-smoke.mjs](../scripts/member-c-phase1-smoke.mjs)

参与提交 df80fb3, bf257c4  
[request L11](../scripts/member-c-phase1-smoke.mjs#L11) · [good L21](../scripts/member-c-phase1-smoke.mjs#L21) · [audit L27](../scripts/member-c-phase1-smoke.mjs#L27) · [login L36](../scripts/member-c-phase1-smoke.mjs#L36) · [summary L50](../scripts/member-c-phase1-smoke.mjs#L50) · [question L92](../scripts/member-c-phase1-smoke.mjs#L92) · [row L93](../scripts/member-c-phase1-smoke.mjs#L93) · [restoredAnswer L125](../scripts/member-c-phase1-smoke.mjs#L125) · [judged L148](../scripts/member-c-phase1-smoke.mjs#L148) · [wrong L166](../scripts/member-c-phase1-smoke.mjs#L166) · [practice L185](../scripts/member-c-phase1-smoke.mjs#L185) · [answerPractice L211](../scripts/member-c-phase1-smoke.mjs#L211) · [refreshed L216](../scripts/member-c-phase1-smoke.mjs#L216)

### [scripts/seed-chat-demo.mjs](../scripts/seed-chat-demo.mjs)

参与提交 df80fb3  
[sql L34](../scripts/seed-chat-demo.mjs#L34) · [quote L39](../scripts/seed-chat-demo.mjs#L39) · [json L41](../scripts/seed-chat-demo.mjs#L41) · [courses L47](../scripts/seed-chat-demo.mjs#L47) · [input L53](../scripts/seed-chat-demo.mjs#L53) · [vectors L56](../scripts/seed-chat-demo.mjs#L56) · [points L94](../scripts/seed-chat-demo.mjs#L94)

### [scripts/test-console-nav.mjs](../scripts/test-console-nav.mjs)

参与提交 df80fb3  
[t L23](../scripts/test-console-nav.mjs#L23)

## 迁移后的位置（按同名文件对应）
- backend/src/main/java/com/edu/aitutor/config/AntiCrawlerConfig.java → [AntiCrawlerConfig.java L1](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerConfig.java#L1)
- backend/src/main/java/com/edu/aitutor/config/AntiCrawlerProperties.java → [AntiCrawlerProperties.java L1](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java#L1)
- backend/src/main/java/com/edu/aitutor/controller/AuthController.java → [AuthController.java L1](../backend/src/main/java/com/edu/aitutor/module/auth/controller/AuthController.java#L1)
- backend/src/main/java/com/edu/aitutor/security/AntiCrawlerFilter.java → [AntiCrawlerFilter.java L1](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L1)
- backend/src/main/java/com/edu/aitutor/security/AntiCrawlerGuard.java → [AntiCrawlerGuard.java L1](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L1)
- backend/src/main/java/com/edu/aitutor/service/impl/AuthServiceImpl.java → [AuthServiceImpl.java L1](../backend/src/main/java/com/edu/aitutor/module/auth/service/AuthServiceImpl.java#L1)
- backend/src/main/java/com/edu/aitutor/util/ClientIpUtil.java → [ClientIpUtil.java L1](../backend/src/main/java/com/edu/aitutor/framework/web/ClientIpUtil.java#L1)

## 历史路径（已变更或不在上述目录）
- `.gitignore` 7243cd2
- `backend/src/main/java/com/edu/aitutor/config/AntiCrawlerConfig.java` af3426c
- `backend/src/main/java/com/edu/aitutor/config/AntiCrawlerProperties.java` af3426c
- `backend/src/main/java/com/edu/aitutor/controller/AuthController.java` af3426c
- `backend/src/main/java/com/edu/aitutor/security/AntiCrawlerFilter.java` af3426c
- `backend/src/main/java/com/edu/aitutor/security/AntiCrawlerGuard.java` af3426c
- `backend/src/main/java/com/edu/aitutor/service/impl/AuthServiceImpl.java` af3426c
- `backend/src/main/java/com/edu/aitutor/util/ClientIpUtil.java` af3426c
- `docs/作业模块使用与验收.md` 712e5a1
